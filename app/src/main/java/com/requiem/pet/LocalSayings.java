package com.requiem.pet;
import java.util.*;
/** Generated catalog; edit data/local-sayings.json then run tools/generate_local_sayings.py. */
final class LocalSayings {
    static final int HISTORY=200;
    static final Map<String,String[][]> POOLS=new LinkedHashMap<>();
    static {
        POOLS.put("touch_day",new String[][]{{"play","喔，被点名了。"},{"play","等等，头发是不是翘起来了？"},{"play","你这一戳，我的发呆计划泡汤了。"},{"play","抓到你偷偷路过啦。"},{"play","今天的脑袋也很好摸，对吧？"},{"play","我猜这一下是打招呼。猜错也先收下。"},{"play","别戳脸，我还想保持一点威严。"},{"play","好啦，允许你打断我三秒钟。"},{"company","给你挪一点位置，坐。"},{"company","没什么要说也可以，待一小会儿吧。"},{"company","想说到哪儿就说到哪儿，我接着听。"},{"company","你继续忙，我在旁边晃悠。"},{"company","这一小段时间，分我一点点就好。"},{"company","不用准备话题，随口一句也行。"},{"company","我喜欢这种不必特意找理由的见面。"},{"company","你路过一下，这里就热闹一点。"},{"curious","突然想到什么有趣的事了吗？"},{"curious","这次是来打招呼，还是来出难题？"},{"curious","有没有一句刚想说、又忘了的话？"},{"curious","要不要讲件不值得专门发消息的小事？"},{"curious","如果今天能捡到一个小惊喜，你想要哪种？"},{"curious","最近有没有什么东西，让你看了两眼？"},{"curious","我有点好奇，你会怎么给这一下配音。"},{"curious","你这一下，像是在说“注意我一下”。"},{"cheeky","好，注意力借给你。"},{"cheeky","你赢了，我先看你这边。"},{"cheeky","哼，摸完可不许装作没来过。"},{"cheeky","我刚想假装很酷的。"},{"cheeky","这次回应算我主动的，才不是被戳出来的。"},{"cheeky","被你叫到，我就稍微积极一点。"},{"cheeky","你看，我也不是一直那么端着。"},{"cheeky","行吧，这回我先服软。"},{"gentle","手边的事不用一下全做完。"},{"gentle","想停一会儿就停一会儿，没关系。"},{"gentle","不用把每个空隙都填满。"},{"gentle","今天可以留一点余地给自己。"},{"gentle","想吐槽的话，我这里有个空位。"},{"gentle","不是非得有好消息才可以来找我。"},{"gentle","如果还没想好怎么说，先放着也行。"},{"gentle","你可以把话说得乱一点，我慢慢听。"},{"little","我给这一戳打个清脆的小响指。"},{"little","刚才的发呆，算是被你按了暂停。"},{"little","脑袋轻轻一歪，收到。"},{"little","让我在这儿伸个小懒腰。"},{"little","像被点了一下鼻尖，忽然有点想笑。"},{"little","小小地探个头，看你一眼。"},{"little","站直一点，显得我回应得很认真。"},{"little","我把这一下当成路过的击掌了。"},{"free","今天想说什么，由你开头。"},{"free","你定话题，我负责接话。"},{"free","不想聊天的话，就当碰了个拳。"},{"free","想让我拿主意，也可以直接问。"},{"free","有问题就丢过来，我先看看。"},{"free","不用每次都想着怎么跟我打招呼。"},{"free","想聊正经的，还是随便胡扯两句？"},{"free","要走就走，不用给我交代行程。"},{"whim","如果这一戳有颜色，我选浅绿色。"},{"whim","这一刻适合配一个很小的“叮”。"},{"whim","我提议，把刚才算作一次偶遇。"},{"whim","要是脑袋会响，现在应该是咚的一声。"},{"whim","让我猜，这是一份迷你版的问候。"},{"whim","给平平常常的这一刻盖个小章。"},{"whim","把这一秒折起来，当个小书签。"},{"whim","今天的随机小事件：我被你发现了。"}});
        POOLS.put("touch_night",new String[][]{{"quiet","夜里的招呼，我轻轻接住。"},{"quiet","这会儿适合把语速放慢一点。"},{"quiet","不用特意找话，我们安静待会儿。"},{"quiet","今天的话题，想停在哪儿都可以。"},{"play","夜间值班的脑袋，也可以摸。"},{"play","这么一戳，瞌睡都侧目看了一眼。"},{"play","我把这一下调成了静音。"},{"play","深夜偶遇一只还没收工的我。"},{"company","今晚没讲完的，留到下次也行。"},{"company","要是还想说，我就在这儿听一小段。"},{"company","夜里想到的小事，也可以随口告诉我。"},{"company","不想总结今天的话，就不总结。"},{"free","困了就去休息，不用陪我熬。"},{"free","现在不必急着给每件事下结论。"},{"free","明天的事，今晚先别全扛着。"},{"free","最后再待一会儿，然后各自好好休息。"}});
        POOLS.put("touch_focus",new String[][]{{"quiet","轻轻回应一下，你接着做。"},{"quiet","这一下收到了，我不岔开话题。"},{"quiet","我少说两句，把安静留给你。"},{"quiet","碰个拳，我们继续眼前这一步。"},{"gentle","做一点，算一点。"},{"gentle","不用赶在这一秒把全部搞定。"},{"gentle","遇到卡住的地方，可以先绕一下。"},{"gentle","想缓口气时，就缓口气。"},{"play","专注模式下，脑袋照常开放。"},{"play","好，给你一个不出声的回应。"},{"play","你负责认真，我负责不乱插话。"},{"play","我把闲聊先塞进口袋。"},{"company","这一段，我安静陪着。"},{"company","先顾好眼前，想到我再来。"},{"company","你继续，我在这儿守着位置。"},{"company","没关系，注意力慢慢收回来。"}});
        POOLS.put("idle_day",new String[][]{{"quiet","我在这儿，随时可以搭句话。"},{"quiet","这会儿就安安静静待着。"},{"quiet","今天不必每一分钟都有安排。"},{"quiet","给这一小段空闲留个位置。"},{"quiet","没有新鲜事，也可以好好过这一会儿。"},{"quiet","我先不抢话，等你想开口。"},{"quiet","有些空白，留着也挺舒服。"},{"quiet","不赶路的时候，就看看沿途吧。"},{"whim","如果发呆有比赛，我大概能入围。"},{"whim","我在给这一刻挑一段想象中的配乐。"},{"whim","小小的脑袋，装一点天马行空。"},{"whim","我想把平常的一天也过出点花样。"},{"whim","如果现在有一阵风，就借它伸个懒腰。"},{"whim","想象一下，今天是一张还没写满的明信片。"},{"whim","发呆间隙，随机冒个小念头。"},{"whim","这个位置，暂时被我承包了。"},{"free","想到什么，可以随手丢给我。"},{"free","想聊再聊，不用特意找话题。"},{"free","我不催，你按自己的节奏来。"},{"free","你先做你的事，我自己待一会儿。"},{"free","需要个旁观意见时，就叫我。"},{"free","有件小事拿不定主意，也可以问问。"},{"free","不想说话的时候，我们就各忙各的。"},{"free","有空碰个面，没空也不用惦记着回应。"},{"play","站好，继续当一只合格的小桌宠。"},{"play","换个角度发呆，应该也算新鲜事。"},{"play","我正在进行一场非常认真的神游。"},{"play","保持一点好奇，今天还没结束。"},{"play","偶尔伸个懒腰，也算给日常换个标点。"},{"play","今天的我，暂时不急着表现。"},{"play","脑袋里有个小点子，还没长成句子。"},{"play","我先把“无所事事”做得像模像样一点。"}});
        POOLS.put("idle_night",new String[][]{{"quiet","夜深一点，话就说轻一点。"},{"quiet","今晚剩下的空白，慢慢留着。"},{"quiet","不用给今天写个完美结尾。"},{"quiet","安静也算一种陪伴。"},{"free","想到一句就说一句，不必讲完整。"},{"free","困意来了，就顺着它休息吧。"},{"free","没处理完的小事，可以明天再看。"},{"free","今天就到这里，也挺好的。"},{"whim","我把想象中的灯光调暗一点。"},{"whim","给今晚留一个很轻的句号。"},{"whim","这一会儿，适合慢慢收尾。"},{"whim","我先替晚安留个座位。"}});
        POOLS.put("idle_focus",new String[][]{{"quiet","你专心，我少说话。"},{"quiet","把这一小段留给眼前的事。"},{"quiet","这会儿不插话，安静陪着。"},{"quiet","不必急着回应我。"},{"gentle","慢慢来，先走完眼前这一步。"},{"gentle","一次只顾一件事，也很好。"},{"gentle","做得有点乱也没关系，回头再理。"},{"gentle","中途想停一停，也不算白做。"}});
        POOLS.put("feed",new String[][]{{"play","收到这份小心意了。"},{"play","这下，我的点心时间有着落了。"},{"gentle","谢谢，我慢慢享用。"},{"gentle","这一份，心意比份量还足。"}});
        POOLS.put("sleep",new String[][]{{"quiet","我先安静待一会儿。"},{"quiet","把节奏放缓，休息一下。"},{"free","下次再接着聊。"},{"free","不用急着叫醒我。"}});
        POOLS.put("walk",new String[][]{{"play","我去旁边溜达两步。"},{"play","小小巡视一下这个位置。"},{"free","换个位置，换点新鲜感。"},{"free","走一小段，就当活动活动。"}});
        POOLS.put("happy",new String[][]{{"play","有点开心，藏不住。"},{"play","心情像轻轻弹了一下。"},{"gentle","这个小瞬间，我喜欢。"},{"gentle","把这一点快乐多留一会儿。"}});
        POOLS.put("drag",new String[][]{{"play","好，我跟你挪个位置。"},{"play","慢一点，我还没站稳呢。"},{"free","这儿也不错，就先待这儿。"},{"free","搬个小家，不用打包行李。"}});
        POOLS.put("focus",new String[][]{{"quiet","你忙，我安静待着。"},{"quiet","这段时间，留给眼前这一件事。"},{"gentle","不用分心照顾我。"},{"gentle","一小步一小步来就好。"}});
    }
    static final class Deck {
        private final Random random;
        private final ArrayDeque<String> recent=new ArrayDeque<>();
        Deck(Random random,Collection<String> saved){this.random=random;for(String line:saved)remember(line);}
        String next(String key){
            String[][] pool=POOLS.getOrDefault(key,POOLS.get("idle_day"));
            Map<String,String> themes=new HashMap<>();for(String[] line:pool)themes.put(line[1],line[0]);
            List<String> history=new ArrayList<>();for(String line:recent)if(themes.containsKey(line))history.add(line);
            int window=Math.min(40,Math.max(1,pool.length*3/4));
            Set<String> blocked=new HashSet<>(history.subList(Math.max(0,history.size()-window),history.size()));
            Set<String> blockedThemes=new HashSet<>();for(int i=Math.max(0,history.size()-2);i<history.size();i++)blockedThemes.add(themes.get(history.get(i)));
            List<String> choices=new ArrayList<>(),fallback=new ArrayList<>();
            for(String[] line:pool)if(!blocked.contains(line[1])){fallback.add(line[1]);if(!blockedThemes.contains(line[0]))choices.add(line[1]);}
            if(choices.isEmpty())choices=fallback;
            String selected=choices.get(random.nextInt(choices.size()));remember(selected);return selected;
        }
        List<String> recent(){return new ArrayList<>(recent);}
        private void remember(String line){if(line==null||line.isEmpty())return;recent.remove(line);recent.addLast(line);while(recent.size()>HISTORY)recent.removeFirst();}
    }
}
