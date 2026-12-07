package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Map;

/** Offline WebView host. A plugin can only request files below its installed directory. */
public final class PluginWebActivity extends Activity {
    private static final String ORIGIN_HOST="plugin.keyflaw.local";
    private static final String ORIGIN="https://plugin.keyflaw.local/";
    private static final Map<String,String> MIME=new HashMap<>();
    static {
        MIME.put("html","text/html");MIME.put("js","application/javascript");
        MIME.put("mjs","application/javascript");MIME.put("css","text/css");
        MIME.put("json","application/json");MIME.put("png","image/png");
        MIME.put("jpg","image/jpeg");MIME.put("jpeg","image/jpeg");
        MIME.put("svg","image/svg+xml");MIME.put("wasm","application/wasm");
        MIME.put("woff2","font/woff2");MIME.put("ttf","font/ttf");
    }

    private WebView web;
    private File pluginDir;

    public static void launch(Context context,String pluginId) {
        Intent intent=new Intent(context,PluginWebActivity.class).putExtra("id",pluginId);
        if(!(context instanceof Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff10141b);
        getWindow().setNavigationBarColor(0xff10141b);
        PluginRegistry.Plugin plugin=PluginRegistry.find(this,getIntent().getStringExtra("id"));
        if(plugin==null){finish();return;}
        pluginDir=plugin.dir;
        web=new WebView(this);
        web.setBackgroundColor(Color.parseColor("#10141b"));
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setBlockNetworkLoads(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setSavePassword(false);
        web.addJavascriptInterface(new HostApi(this,plugin.permissions),"Keyflaw");
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request) {
                return serve(request.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) {
                return true;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,String url) {
                return true;
            }
        });
        setContentView(web,new FrameLayout.LayoutParams(-1,-1));
        web.loadUrl(ORIGIN+plugin.entry);
    }

    private WebResourceResponse serve(android.net.Uri uri) {
        try {
            if(uri==null||!"https".equals(uri.getScheme())||!ORIGIN_HOST.equals(uri.getHost())
                    ||uri.getPort()!=-1||uri.getUserInfo()!=null)return deny();
            String relative=uri.getPath()==null?"":uri.getPath().replaceFirst("^/","");
            if(relative.length()==0||relative.indexOf('\0')>=0)return deny();
            File root=pluginDir.getCanonicalFile();
            File file=new File(root,relative).getCanonicalFile();
            String rootPrefix=root.getPath()+File.separator;
            if(!file.getPath().startsWith(rootPrefix)||!file.isFile())return deny();
            String name=file.getName();
            int dot=name.lastIndexOf('.');
            if(dot<0||dot==name.length()-1)return deny();
            String mime=MIME.get(name.substring(dot+1).toLowerCase(java.util.Locale.US));
            if(mime==null)return deny();
            return new WebResourceResponse(mime,"UTF-8",new FileInputStream(file));
        } catch(Exception ignored) {
            return deny();
        }
    }

    private WebResourceResponse deny() {
        return new WebResourceResponse("text/plain","UTF-8",404,"Not found",
                new HashMap<String,String>(),new java.io.ByteArrayInputStream(new byte[0]));
    }

    @Override public void onBackPressed() {
        // Navigation is intentionally disabled; Back always leaves the plugin.
        finish();
    }

    @Override protected void onDestroy() {
        if(web!=null) {
            web.stopLoading();
            web.removeJavascriptInterface("Keyflaw");
            web.destroy();
            web=null;
        }
        super.onDestroy();
    }
}
