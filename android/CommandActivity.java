package io.github.charliew20192025.warstrategyww2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CommandActivity extends Activity {
    private static final String HOST="appassets.androidplatform.net";
    private static final String ENTRY="https://"+HOST+"/game/index.html";
    private WebView view;
    private ValueCallback<Uri[]> incoming;
    private byte[] outgoing;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean leaving;

    private boolean valid(Uri uri) {
        return uri!=null && "https".equals(uri.getScheme()) && HOST.equals(uri.getHost())
            && uri.getPort()==-1 && uri.getUserInfo()==null && uri.getPath()!=null
            && uri.getPath().matches("/game/(regiments/)?[A-Za-z0-9_-]+\\.(html|js|json|png|webp|ico)");
    }
    private WebResourceResponse forbidden() {
        return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",
            Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
    }
    private WebResourceResponse asset(Uri uri) {
        if(!valid(uri)) return forbidden();
        String path=uri.getPath().substring(1), mime;
        switch(path.substring(path.lastIndexOf('.')+1)){
            case "js": mime="application/javascript";break;
            case "html": mime="text/html";break;
            case "json": mime="application/json";break;
            case "png": mime="image/png";break;
            case "webp": mime="image/webp";break;
            default: mime="image/x-icon";
        }
        try {
            return new WebResourceResponse(mime,mime.startsWith("image")?null:"UTF-8",
                getAssets().open(path,AssetManager.ACCESS_STREAMING));
        }catch(IOException e){return forbidden();}
    }
    private void say(String msg) {
        runOnUiThread(()->Toast.makeText(this,msg,Toast.LENGTH_LONG).show());
    }
    private void exitDialog() {
        if(leaving||isFinishing())return;
        leaving=true;
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("离开战区？")
            .setMessage("未保存的行动可能丢失。可以返回游戏，先保存战役。")
            .setPositiveButton("退出游戏",(d,n)->finish())
            .setNegativeButton("继续游戏",null).create();
        dialog.setOnDismissListener(d->leaving=false);dialog.show();
    }
    @Override public void onBackPressed(){exitDialog();}
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::exitDialog);
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.rgb(10,23,25));
        try{view=new WebView(this);}catch(RuntimeException e){
            new AlertDialog.Builder(this).setTitle("无法启动战役")
                .setMessage("请先安装或更新 Android System WebView，再重新打开游戏。")
                .setPositiveButton("关闭",(d,n)->finish()).setCancelable(false).show();return;
        }
        frame.addView(view,new FrameLayout.LayoutParams(-1,-1));
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            frame.setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(a.left,a.top,a.right,a.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(frame);
        view.setBackgroundColor(Color.rgb(10,23,25));
        WebSettings options=view.getSettings();
        options.setJavaScriptEnabled(true);
        options.setDomStorageEnabled(true);
        options.setAllowContentAccess(false);
        options.setAllowFileAccess(false);
        options.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        options.setSupportZoom(false);
        options.setSupportMultipleWindows(false);
        options.setJavaScriptCanOpenWindowsAutomatically(false);
        view.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                return !valid(req.getUrl())||!"/game/index.html".equals(req.getUrl().getPath());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                return "GET".equals(req.getMethod())?asset(req.getUrl()):forbidden();
            }
            @Override public void onPageFinished(WebView w,String url){
                if(url.startsWith(ENTRY))w.evaluateJavascript(
                    "Boolean(document.querySelector('#shadow-door'))",ok->{
                       if("false".equals(ok))say("游戏未能启动。请更新 Android System WebView 后重试。");
                    });
            }
        });
        view.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> answer,FileChooserParams params){
                if(incoming!=null)incoming.onReceiveValue(null);
                incoming=answer;
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/json","text/plain","application/octet-stream"});
                try{startActivityForResult(pick,41);}
                catch(ActivityNotFoundException e){answer.onReceiveValue(null);incoming=null;say("找不到系统文件选择器");}
                return true;
            }
        });
        view.addJavascriptInterface(new Exporter(),"WW2Files");
        view.loadUrl(ENTRY);
    }
    public final class Exporter {
        @JavascriptInterface public void save(String type,String data) {
            if(data==null||data.length()>20000000||!("json".equals(type)||"png".equals(type)))return;
            final boolean pic="png".equals(type);
            final byte[] bytes;
            try{
                bytes=pic?Base64.decode(data,Base64.DEFAULT):data.getBytes(StandardCharsets.UTF_8);
            }catch(IllegalArgumentException e){say("导出数据无效");return;}
            if(pic&&(bytes.length<8||bytes[0]!=(byte)137||bytes[1]!=80||bytes[2]!=78||bytes[3]!=71))return;
            if(!pic&&!data.startsWith("{"))return;
            runOnUiThread(()->{
                if(outgoing!=null||isFinishing()||isDestroyed())return;
                outgoing=bytes;
                Intent pick=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(pic?"image/png":"application/json")
                    .putExtra(Intent.EXTRA_TITLE,"WW2_"+System.currentTimeMillis()+"."+type);
                try{startActivityForResult(pick,42);}
                catch(ActivityNotFoundException e){outgoing=null;say("找不到系统文件选择器");}
            });
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent reply) {
        super.onActivityResult(code,result,reply);
        Uri uri=result==RESULT_OK&&reply!=null?reply.getData():null;
        if(uri!=null&&!"content".equals(uri.getScheme()))uri=null;
        if(code==41&&incoming!=null){incoming.onReceiveValue(uri==null?null:new Uri[]{uri});incoming=null;}
        if(code==42){
            final byte[] raw=outgoing;outgoing=null;
            final Uri target=uri;
            if(target!=null&&raw!=null)io.execute(()->{
                try(OutputStream out=getContentResolver().openOutputStream(target,"wt")){
                    if(out==null)throw new IOException();
                    out.write(raw);out.flush();say("已导出到所选位置");
                }catch(IOException|SecurityException e){say("无法写入，请重新选择保存位置");}
            });
        }
    }
    @Override protected void onPause(){if(view!=null)view.onPause();super.onPause();}
    @Override protected void onResume(){super.onResume();if(view!=null)view.onResume();}
    @Override protected void onDestroy(){if(view!=null)view.destroy();io.shutdown();super.onDestroy();}
}
