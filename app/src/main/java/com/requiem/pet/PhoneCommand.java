package com.requiem.pet;

/** Local single-step allowlist. Chat/model output never enters this parser automatically. */
final class PhoneCommand {
    final String kind,argument,description,appName;
    private PhoneCommand(String kind,String argument,String description){this(kind,argument,description,"");}
    private PhoneCommand(String kind,String argument,String description,String appName){this.kind=kind;this.argument=argument;this.description=description;this.appName=appName;}
    private static String clean(String raw){return raw.trim().replaceFirst("[。！!]+$","").replaceFirst("^(?:麻烦你|麻烦)?(?:请帮我|帮我|帮忙|请|我想)?","").trim();}
    static boolean looksLikeVoiceCommand(String raw){
        if(raw==null||raw.length()>120||PhoneIntent.nonAction(raw))return false;
        String text=clean(raw);
        if(text.matches(".*([?？]|怎么|如何|为什么|是什么|有什么|能不能|是否).*"))return false;
        if(text.startsWith("打开")||text.startsWith("启动")||text.startsWith("点击")||text.startsWith("关闭")||text.startsWith("移除"))return true;
        if(text.equals("静音"))return false;
        if(VolumeCommand.requested(text))return true;
        try{parse(text);return true;}catch(IllegalArgumentException ignored){return false;}
    }
    static PhoneCommand parse(String raw){
        if(raw==null||raw.trim().isEmpty())throw new IllegalArgumentException("请先输入或说出手机指令");
        if(raw.length()>120)throw new IllegalArgumentException("一次只执行一条简短指令（最多120字）");
        if(PhoneIntent.nonAction(raw))throw new IllegalArgumentException("这句话像询问、描述或否定，未执行手机操作；请明确说出要做的操作");
        String text=clean(raw);
        if(text.matches("(?:设置|设为|设成|开启|打开|切换到)?(?:手机|系统)?静音(?:模式)?|(?:把)?(?:手机|铃声|通知)(?:设置为|设为|设成|调成|调为|切换到)静音(?:模式)?"))return new PhoneCommand("ringer","silent","设置铃声和通知静音（媒体音量不变）");
        if(text.matches("取消静音|关闭静音(?:模式)?|恢复响铃|(?:设置|设为|切换到)(?:响铃|正常)(?:模式)?"))return new PhoneCommand("ringer","normal","恢复手机响铃");
        if(text.matches("(?:设置|设为|开启|打开|切换到)(?:手机)?(?:振动|震动)(?:模式)?"))return new PhoneCommand("ringer","vibrate","设置手机振动模式");
        VolumeCommand volume=VolumeCommand.parse(text);
        if(volume!=null)return new PhoneCommand("volume",volume.encoded(),"调整"+volume.label()+"音量");
        if(text.matches("(?:打开|开启|开|点亮)(?:手机)?(?:手电筒|闪光灯)"))return new PhoneCommand("torch","on","打开手电筒");
        if(text.matches("(?:关闭|关掉|关|熄灭)(?:手机)?(?:手电筒|闪光灯)"))return new PhoneCommand("torch","off","关闭手电筒");
        String rotation=RotationCommand.parse(text);if(rotation!=null)return new PhoneCommand("rotation",rotation,"调整屏幕自动旋转与方向锁定");
        java.util.regex.Matcher toggle=java.util.regex.Pattern.compile("^把((?i:wi[ -]?fi|wlan)|蓝牙|无线网络|定位|热点|个人热点|省电模式)(打开|开启|关闭|关掉)$").matcher(text);
        if(toggle.matches())text=toggle.group(2)+toggle.group(1);
        PhoneSettingsRequest setting=PhoneSettingsRequest.parse(text);
        if(setting!=null)return new PhoneCommand("settings",setting.page,"打开"+(setting.appName.isEmpty()?"":"「"+setting.appName+"」的")+setting.title+"（由你手动调整）",setting.appName);
        if(text.matches(".*(然后|并且|接着|之后|顺便|同时).*"))throw new IllegalArgumentException("一次只执行一个操作");
        if(text.startsWith("关掉"))text="关闭"+text.substring(2);
        if(text.matches("把.{1,60}(?:关掉|关闭|退出)|退出.{1,60}")){
            String app=text.replaceFirst("^把","").replaceFirst("^退出","").replaceFirst("(?:关掉|关闭|退出)$","").trim();
            if(app.matches("当前应用|这个应用|当前程序|这个程序|应用|(?i:当前app|这个app)"))text="关闭当前应用";else text="关闭"+app;
        }
        if(text.matches("关闭(当前)?(应用|程序|(?i:app))|退出当前应用|移除(当前)?(应用|任务|任务卡片)|移除最近任务卡片"))return new PhoneCommand("remove_task","","移除当前应用的最近任务卡片（不强制停止后台）");
        if(text.startsWith("关闭")||text.startsWith("移除")){
            String app=text.substring(2).trim().replaceFirst("^一下","").replaceFirst("(的)?(最近)?任务卡片$","").trim();
            if(app.isEmpty()||app.matches(".*(全部|所有|后台|然后|并且|接着|之后|再打开).*"))throw new IllegalArgumentException("一次只移除一个指定应用的任务卡片，例如：关闭微信");
            return new PhoneCommand("remove_task",app,"移除「"+app+"」的最近任务卡片（不强制停止后台）");
        }
        if(text.matches("返回|返回上一页|返回上一步"))return new PhoneCommand("back","","返回上一页");
        if(text.matches("回桌面|回到桌面|返回桌面|回主页|回到主页"))return new PhoneCommand("home","","回到手机桌面");
        if(text.matches("最近任务|打开最近任务|查看最近任务|多任务"))return new PhoneCommand("recents","","打开最近任务");
        String[][] directions={{"up","向上滑动"},{"down","向下滑动"},{"left","向左滑动"},{"right","向右滑动"}};
        for(String[] direction:directions){String name=direction[1].substring(1,2);if(text.matches("((向|往)?"+name+"滑(动)?|滑到"+name+"面)"))return new PhoneCommand("swipe",direction[0],direction[1]+"一次");}
        if(text.startsWith("打开")||text.startsWith("启动")){
            String app=text.substring(2).trim().replaceFirst("^一下","");if(app.isEmpty())throw new IllegalArgumentException("请指定应用名称，例如：打开微信");
            if(app.matches(".*(然后|并且|接着|之后|再打开).*"))throw new IllegalArgumentException("一次只执行一个操作");
            return new PhoneCommand("open",app,"打开应用："+app);
        }
        if(text.startsWith("点击")){
            String label=text.substring(2).trim().replaceAll("^[“\"「]|[”\"」]$","");
            if(label.isEmpty())throw new IllegalArgumentException("请指定屏幕上的文字，例如：点击搜索");
            if(label.matches(".*(支付|付款|转账|购买|删除|发送|确认|授权|允许|密码|验证码|解锁).*"))throw new IllegalArgumentException("试用版暂不执行支付、发送、删除或授权等按钮操作，请手动完成");
            return new PhoneCommand("click",label,"点击屏幕上文字完全匹配的「"+label+"」");
        }
        throw new IllegalArgumentException("暂支持：设置静音、恢复响铃、振动模式、调整媒体音量、打开系统设置页面、打开应用、关闭当前应用或关闭指定应用的任务卡片、返回、回到桌面、最近任务、向上/下/左/右滑动、点击指定文字");
    }
}
