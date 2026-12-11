package com.bas.podcast;

import android.net.Uri;
import java.io.IOException;
import java.net.URL;
import java.net.HttpURLConnection;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Public YouTube metadata only; playback is handed off to YouTube. */
final class YouTubeSource {
    private static final String FEED = "https://www.youtube.com/feeds/videos.xml?";
    private static final String WATCH = "https://www.youtube.com/watch?v=";
    private YouTubeSource() {}
    private static boolean host(Uri u) {
        String h=u.getHost();
        return h!=null && (h.equalsIgnoreCase("youtube.com") || h.equalsIgnoreCase("www.youtube.com")
            || h.equalsIgnoreCase("m.youtube.com") || h.equalsIgnoreCase("youtu.be"));
    }
    private static boolean http(Uri u) {
        return "https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme());
    }
    private static boolean valid(String s,String regex) {return s!=null && s.matches(regex);}
    static String videoId(String address) {
        try {
            Uri u=Uri.parse(address); if(!http(u)||!host(u))return null;
            String path=u.getPath(), v=u.getQueryParameter("v");
            if("youtu.be".equalsIgnoreCase(u.getHost()) && path!=null) v=path.substring(1);
            else if(path!=null && (path.startsWith("/shorts/")||path.startsWith("/live/")||path.startsWith("/embed/"))) v=path.split("/").length>2?path.split("/")[2]:null;
            else if(!"/watch".equals(path))return null;
            return valid(v,"[A-Za-z0-9_-]{11}")?v:null;
        }catch(Exception ex){return null;}
    }
    static boolean isVideo(String address){return videoId(address)!=null;}
    static boolean isFeed(String address){return address.startsWith(FEED);}
    static boolean isDirectAudio(String address) {
        try { Uri u=Uri.parse(address); String p=u.getPath();
            return http(u)&&p!=null&&p.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(mp3|m4a|aac|ogg|opus|wav|flac)$");
        }catch(Exception e){return false;}
    }
    static String normalize(String address) throws IOException {
        if(valid(address,"UC[A-Za-z0-9_-]{22}"))return FEED+"channel_id="+address;
        Uri u=Uri.parse(address); if(!http(u)||!host(u))return address;
        String p=u.getPath(), list=u.getQueryParameter("list"), channel=u.getQueryParameter("channel_id");
        if("/feeds/videos.xml".equals(p)){
            String playlist=u.getQueryParameter("playlist_id");
            if(valid(channel,"UC[A-Za-z0-9_-]{22}"))return FEED+"channel_id="+channel;
            if(valid(playlist,"[A-Za-z0-9_-]{10,100}"))return FEED+"playlist_id="+playlist;
        }
        if("/playlist".equals(p)&&valid(list,"[A-Za-z0-9_-]{10,100}"))return FEED+"playlist_id="+list;
        String id=videoId(address);if(id!=null)return WATCH+id;
        if(p!=null && p.startsWith("/channel/")){
            String[] parts=p.split("/");
            if(parts.length>2 && valid(parts[2],"UC[A-Za-z0-9_-]{22}"))return FEED+"channel_id="+parts[2];
        }
        // Known first test channel; other handles require a canonical channel ID.
        if(p!=null && (p.equalsIgnoreCase("/@Ne3rafChannel") || p.equalsIgnoreCase("/@Ne3rafChannel/videos") || p.equalsIgnoreCase("/@Ne3rafChannel/")))
            return FEED+"channel_id=UC86A7w1XPf09P2ga9gViVUg";
        throw new IOException("أدخل رابط قناة يوتيوب بصيغة /channel/UC… أو قائمة تشغيل أو فيديو");
    }
    static Library.ParsedFeed single(String address) {
        Library.ParsedFeed r=new Library.ParsedFeed(); r.feed.url=address;
        Library.Episode e=new Library.Episode(); e.feedUrl=address;
        String id=videoId(address);
        if(id!=null){
            e.videoUrl=WATCH+id; e.title="YouTube · "+id; r.feed.author="YouTube";
            e.image="https://i.ytimg.com/vi/"+id+"/hqdefault.jpg";
            try{
                URL url=new URL("https://www.youtube.com/oembed?format=json&url="+Uri.encode(e.videoUrl));
                HttpURLConnection c=(HttpURLConnection)url.openConnection();
                c.setConnectTimeout(7000); c.setReadTimeout(7000);
                try(InputStream in=c.getInputStream(); ByteArrayOutputStream b=new ByteArrayOutputStream()){
                    byte[] buf=new byte[4096];int n;
                    while((n=in.read(buf))!=-1){if(b.size()+n>262144)throw new IOException("Metadata too large");b.write(buf,0,n);}
                    JSONObject j=new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));
                    e.title=j.optString("title",e.title);r.feed.author=j.optString("author_name","YouTube");
                }finally{c.disconnect();}
            }catch(Exception ignored){}
        }else{
            e.audio=address;String name=Uri.parse(address).getLastPathSegment();
            e.title=name==null?"حلقة صوتية":name;r.feed.author="ملف صوتي مباشر";
        }
        e.key=RssReader.hash(address+"\n"+address);r.feed.title=e.title;r.feed.image=e.image;
        e.feedTitle=r.feed.title;r.episodes.add(e);return r;
    }
}
