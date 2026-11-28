package com.requiem.pet;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.Base64;
import java.io.*;

/** Decode just the explicitly shared content URI; no storage permission or persistent image file. */
final class SharedImage {
    static Bitmap preview(String encoded){byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=4;return BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);}
    static String read(Context context,Uri uri)throws IOException{
        if(uri==null||!"content".equals(uri.getScheme())||uri.getAuthority()==null)throw new IllegalArgumentException("请通过系统分享一张图片，不支持文件路径或远程图片地址");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream input=context.getContentResolver().openInputStream(uri)){if(input==null)throw new IOException("无法读取分享图片");byte[] block=new byte[8192];int n;while((n=input.read(block))!=-1){if(Thread.currentThread().isInterrupted())throw new IOException("已取消");if(bytes.size()+n>SharedAsk.MAX_IMAGE_BYTES)throw new IllegalArgumentException("图片超过16 MiB，请缩小图片后再分享");bytes.write(block,0,n);}}
        byte[] source=bytes.toByteArray();BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(source,0,source.length,bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IllegalArgumentException("分享内容不是可读取的图片");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while((long)Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>2048)options.inSampleSize*=2;
        Bitmap bitmap=BitmapFactory.decodeByteArray(source,0,source.length,options);if(bitmap==null)throw new IllegalArgumentException("无法解码分享图片，请换用 PNG、JPEG 或 WebP");
        try{
            int orientation=1;try{orientation=new ExifInterface(new ByteArrayInputStream(source)).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}catch(IOException ignored){}
            Matrix matrix=new Matrix();switch(orientation){case 2:matrix.setScale(-1,1);break;case 3:matrix.setRotate(180);break;case 4:matrix.setRotate(180);matrix.postScale(-1,1);break;case 5:matrix.setRotate(90);matrix.postScale(-1,1);break;case 6:matrix.setRotate(90);break;case 7:matrix.setRotate(-90);matrix.postScale(-1,1);break;case 8:matrix.setRotate(-90);break;default:break;}
            if(!matrix.isIdentity()){Bitmap corrected=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),matrix,true);if(corrected!=bitmap){bitmap.recycle();bitmap=corrected;}}
            // Flatten transparency onto white before JPEG encoding.
            Bitmap opaque=Bitmap.createBitmap(bitmap.getWidth(),bitmap.getHeight(),Bitmap.Config.ARGB_8888);try{Canvas canvas=new Canvas(opaque);canvas.drawColor(Color.WHITE);canvas.drawBitmap(bitmap,0,0,null);ByteArrayOutputStream encoded=new ByteArrayOutputStream();if(!opaque.compress(Bitmap.CompressFormat.JPEG,88,encoded)||encoded.size()>6*1024*1024)throw new IllegalArgumentException("图片转换后仍过大，请缩小后重试");return Base64.encodeToString(encoded.toByteArray(),Base64.NO_WRAP);}finally{opaque.recycle();}
        }finally{bitmap.recycle();}
    }
}
