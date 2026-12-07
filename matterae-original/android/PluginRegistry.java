package com.ryn.keyflaw.plugins;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/** Installs and discovers offline HTML/JS plugins. ZIP files can never install DEX code. */
public final class PluginRegistry {
    public static final String HOST_API="1.0";
    private static final Pattern ID=Pattern.compile("^[a-z0-9][a-z0-9-]{0,39}$");
    private static final long MAX_BYTES=30L<<20;
    private static final int MAX_FILES=200;
    private static final int MAX_ENTRIES=240;
    private static final int MAX_MANIFEST_BYTES=64*1024;
    private static final Set<String> KNOWN_PERMISSIONS=Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("layers.read","media.read","keyframes.write")));

    public static final class Plugin {
        public final String id,name,version,description,entry;
        public final Set<String> permissions;
        public final File dir;
        Plugin(String id,String name,String version,String description,String entry,Set<String> permissions,File dir) {
            this.id=id;this.name=name;this.version=version;this.description=description;
            this.entry=entry;this.permissions=Collections.unmodifiableSet(new HashSet<>(permissions));this.dir=dir;
        }
    }

    public static File root(Context context){return new File(context.getFilesDir(),"plugins");}

    public static List<Plugin> scan(Context context) {
        List<Plugin> result=new ArrayList<>();
        File[] children=root(context).listFiles();
        if(children==null)return result;
        Arrays.sort(children);
        for(File directory:children) {
            try {
                if(!directory.isDirectory())continue;
                Plugin plugin=read(directory);
                if(plugin!=null)result.add(plugin);
            } catch(Exception ignored) { }
        }
        return result;
    }

    public static Plugin find(Context context,String id) {
        if(id==null||!ID.matcher(id).matches())return null;
        for(Plugin plugin:scan(context))if(plugin.id.equals(id))return plugin;
        return null;
    }

    private static boolean inside(File root,File candidate) throws IOException {
        String prefix=root.getCanonicalPath()+File.separator;
        return candidate.getCanonicalPath().startsWith(prefix);
    }

    private static boolean safeRelativePath(String path) {
        if(path==null||path.trim().isEmpty()||path.startsWith("/")||path.indexOf('\0')>=0||path.indexOf('\\')>=0)return false;
        String[] parts=path.split("/");
        for(String part:parts)if(part.isEmpty()||".".equals(part)||"..".equals(part))return false;
        return !path.matches("^[A-Za-z]:.*");
    }

    private static Plugin read(File directory) throws Exception {
        File root=directory.getCanonicalFile();
        File manifest=new File(root,"manifest.json").getCanonicalFile();
        if(!inside(root,manifest)||!manifest.isFile()||manifest.length()>MAX_MANIFEST_BYTES)return null;
        JSONObject json=new JSONObject(readAll(new FileInputStream(manifest),MAX_MANIFEST_BYTES));
        String id=json.getString("id");
        if(!ID.matcher(id).matches()||!id.equals(root.getName()))return null;
        if(!HOST_API.equals(json.optString("hostApi","")))return null;
        String entry=json.optString("entry","index.html");
        if(!safeRelativePath(entry))return null;
        File entryFile=new File(root,entry).getCanonicalFile();
        if(!inside(root,entryFile)||!entryFile.isFile())return null;
        Set<String> permissions=new HashSet<>();
        JSONArray array=json.optJSONArray("permissions");
        if(array!=null)for(int i=0;i<array.length();i++) {
            String permission=array.getString(i);
            if(!KNOWN_PERMISSIONS.contains(permission))return null;
            permissions.add(permission);
        }
        return new Plugin(id,json.optString("name",id),json.optString("version","0"),
                json.optString("description",""),entry,permissions,root);
    }

    /** Installs a ZIP with manifest.json at its root; invalid updates leave the old plugin intact. */
    public static String installZip(Context context,InputStream source) throws Exception {
        if(source==null)throw new IOException("No ZIP stream was supplied");
        File temporary=new File(context.getCacheDir(),"plugin-install-"+System.nanoTime());
        if(!temporary.mkdirs())throw new IOException("Cannot create temporary plugin folder");
        File target=null,backup=null;
        boolean movedOld=false,movedNew=false;
        try {
            long totalBytes=0L;
            int entryCount=0,fileCount=0;
            Set<String> names=new HashSet<>();
            String temporaryPrefix=temporary.getCanonicalPath()+File.separator;
            // The caller owns the SAF/asset InputStream and closes it exactly once.
            // ZipInputStream.close() must not close the document-provider stream here.
            InputStream nonClosing=new FilterInputStream(source) {
                @Override public void close() { /* caller owns source */ }
            };
            try(ZipInputStream input=new ZipInputStream(new BufferedInputStream(nonClosing))) {
                ZipEntry entry;
                byte[] buffer=new byte[16384];
                while((entry=input.getNextEntry())!=null) {
                    if(++entryCount>MAX_ENTRIES)throw new IOException("Too many ZIP entries");
                    String name=entry.getName();
                    String checkedName=entry.isDirectory()&&name.endsWith("/")?name.substring(0,name.length()-1):name;
                    if(!safeRelativePath(checkedName))throw new IOException("Unsafe path in ZIP");
                    if(!names.add(name))throw new IOException("Duplicate ZIP path: "+name);
                    File output=new File(temporary,name).getCanonicalFile();
                    if(!output.getPath().startsWith(temporaryPrefix))throw new IOException("ZIP path escapes its folder");
                    if(entry.isDirectory()) {
                        if(!output.mkdirs()&&!output.isDirectory())throw new IOException("Cannot create ZIP folder");
                        continue;
                    }
                    if(++fileCount>MAX_FILES)throw new IOException("Too many plugin files");
                    File parent=output.getParentFile();
                    if(parent!=null&&!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create plugin folder");
                    try(OutputStream stream=new BufferedOutputStream(new FileOutputStream(output))) {
                        int count;
                        while((count=input.read(buffer))!=-1) {
                            if(count==0)continue;
                            totalBytes+=count;
                            if(totalBytes>MAX_BYTES)throw new IOException("Plugin exceeds the 30 MB limit");
                            stream.write(buffer,0,count);
                        }
                    }
                }
            }

            File temporaryManifest=new File(temporary,"manifest.json");
            if(!temporaryManifest.isFile()||temporaryManifest.length()>MAX_MANIFEST_BYTES)
                throw new IOException("ZIP must contain a small manifest.json at its root");
            JSONObject json=new JSONObject(readAll(new FileInputStream(temporaryManifest),MAX_MANIFEST_BYTES));
            String id=json.optString("id","");
            if(!ID.matcher(id).matches())throw new IOException("Invalid plugin id");
            if(!HOST_API.equals(json.optString("hostApi","")))
                throw new IOException("Plugin needs hostApi "+HOST_API);
            String entry=json.optString("entry","index.html");
            if(!safeRelativePath(entry))throw new IOException("Invalid plugin entry path");
            File entryFile=new File(temporary,entry).getCanonicalFile();
            if(!entryFile.getPath().startsWith(temporaryPrefix)||!entryFile.isFile())
                throw new IOException("Plugin entry file is missing or unsafe");
            JSONArray permissionArray=json.optJSONArray("permissions");
            if(permissionArray!=null)for(int i=0;i<permissionArray.length();i++) {
                String permission=permissionArray.getString(i);
                if(!KNOWN_PERMISSIONS.contains(permission))throw new IOException("Unknown permission: "+permission);
            }

            File pluginRoot=root(context);
            if(!pluginRoot.exists()&&!pluginRoot.mkdirs())throw new IOException("Cannot create plugin storage");
            target=new File(pluginRoot,id);
            backup=new File(pluginRoot,".backup-"+id+"-"+System.nanoTime());
            if(target.exists()) {
                if(!target.renameTo(backup))throw new IOException("Could not protect the previous plugin during update");
                movedOld=true;
            }
            if(!temporary.renameTo(target))throw new IOException("Could not move plugin into app storage");
            movedNew=true;
            Plugin installed=read(target);
            if(installed==null)throw new IOException("Plugin validation failed after extraction");
            if(movedOld)deleteTree(backup);
            return id;
        } catch(Exception failure) {
            if(movedNew&&target!=null)deleteTree(target);
            if(movedOld&&backup!=null&&backup.exists()&&!backup.renameTo(target))
                failure.addSuppressed(new IOException("Could not restore the previous plugin folder"));
            throw failure;
        } finally {
            deleteTree(temporary);
        }
    }

    public static void uninstall(Context context,String id) {
        if(id==null||!ID.matcher(id).matches())return;
        File pluginRoot=root(context);
        File target=new File(pluginRoot,id);
        try { if(inside(pluginRoot,target))deleteTree(target); } catch(Exception ignored) { }
    }

    static void deleteTree(File file) {
        if(file==null||!file.exists())return;
        File[] children=file.listFiles();
        if(children!=null)for(File child:children)deleteTree(child);
        file.delete();
    }

    static String readAll(InputStream input) throws IOException {
        return readAll(input,MAX_BYTES);
    }

    private static String readAll(InputStream input,long maxBytes) throws IOException {
        try(InputStream stream=input;ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[8192];
            int count;
            long total=0L;
            while((count=stream.read(buffer))!=-1) {
                if(count==0)continue;
                total+=count;
                if(total>maxBytes)throw new IOException("File exceeds size limit");
                output.write(buffer,0,count);
            }
            return output.toString("UTF-8");
        }
    }
}
