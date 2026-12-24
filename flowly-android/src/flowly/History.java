package ru.merwleem.flowly;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import org.json.*;
import java.util.ArrayList;

/** Only accessed on the UI thread. No codes, addresses, gestures or media. */
final class History {
    private static final String DATA="recent";
    static final int LIMIT=100;
    static final class Entry {
        final long id,when,seconds;
        final boolean host,control;
        final String peer;
        Entry(long id,long when,long seconds,boolean host,boolean control,String peer){
            this.id=id;this.when=when;this.seconds=seconds;this.host=host;this.control=control;this.peer=peer;
        }
        Entry(JSONObject o)throws JSONException{
            this(o.getLong("id"),o.getLong("when"),o.getLong("seconds"),
                    o.getBoolean("host"),o.getBoolean("control"),o.getString("peer"));
        }
        JSONObject json()throws JSONException{
            return new JSONObject().put("id",id).put("when",when).put("seconds",seconds)
                    .put("host",host).put("control",control).put("peer",peer);
        }
    }
    static SharedPreferences prefs(Context app){return app.getSharedPreferences("prefs",Context.MODE_PRIVATE);}
    static boolean enabled(Context app){return prefs(app).getBoolean("history",true);}
    static ArrayList<Entry> list(Context app){
        ArrayList<Entry> out=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(prefs(app).getString(DATA,"[]"));
            for(int i=0;i<a.length()&&i<LIMIT;i++)try{out.add(new Entry(a.getJSONObject(i)));}catch(JSONException ignored){}
        }catch(JSONException ignored){}
        return out;
    }
    private static void write(Context app,ArrayList<Entry> entries){
        JSONArray a=new JSONArray();
        for(Entry e:entries){
            if(a.length()==LIMIT)break;
            try{a.put(e.json());}catch(JSONException ignored){}
        }
        prefs(app).edit().putString(DATA,a.toString()).apply();
    }
    static void clear(Context app){prefs(app).edit().remove(DATA).apply();}
    static void remove(Context app,long id){
        ArrayList<Entry> entries=list(app);
        entries.removeIf(e->e.id==id);
        write(app,entries);
    }
    static void start(Session s){
        if(!enabled(s.app)||s.recorded||s.liveAt==0||s.closed)return;
        long time=System.currentTimeMillis()-Math.max(0,SystemClock.elapsedRealtime()-s.liveAt);
        ArrayList<Entry> entries=list(s.app);
        entries.add(0,new Entry(s.id,time,-1,s.host,s.everAllowed,s.peer));
        write(s.app,entries);s.recorded=true;
    }
    static void finish(Session s,long duration){
        if(!s.recorded)return;
        ArrayList<Entry> entries=list(s.app);
        for(int i=0;i<entries.size();i++){
            Entry e=entries.get(i);
            if(e.id==s.id){
                entries.set(i,new Entry(e.id,e.when,Math.max(1,duration/1000),e.host,s.everAllowed,e.peer));
                write(s.app,entries);break;
            }
        }
        s.recorded=false;
    }
}
