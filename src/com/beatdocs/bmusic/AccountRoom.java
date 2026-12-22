package com.beatdocs.bmusic;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.os.*;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

public final class AccountRoom extends Activity implements AccountSession.Events,AccountDiscovery.Events {
    static final int REQUEST=726;
    static void openGuide(Studio ui){ui.startActivityForResult(new Intent(ui,AccountRoom.class).putExtra("linkGuide",true),REQUEST);}
    private final LinkGuide guide=new LinkGuide(this);
    static void open(Studio ui){ui.startActivityForResult(new Intent(ui,AccountRoom.class),REQUEST);}
    static void receive(Studio ui){
        ui.startActivityForResult(new Intent(ui,AccountRoom.class).putExtra("receive",true),REQUEST);
    }
    private Skin skin;
    private MediaSession media;
    private LocalAccount account;private AccountDiscovery discovery;private AccountSession session;
    private RoomPlayback player;private LinearLayout root,body,peers;private TextView notice,title,clock;
    private ListView library;private Button toggle,expand,collapse,filter;private boolean bigVideo;private SeekBar scrub;private SurfaceView video;
    private JSONArray tracks;private JSONObject lists;private String group="";private int current=-1,position,duration;
    private boolean dark,playing,dragging,inRoom;private String lastError="";
    int dp(int v){return Math.round(getResources().getDisplayMetrics().density*v);}
    @Override public void onCreate(Bundle saved){
        dark=getSharedPreferences("practice",0).getBoolean(StudioSettings.DARK,false);
        setTheme(dark?R.style.StudioNight:R.style.StudioTheme);super.onCreate(saved);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        skin=new Skin(this,dark,()->getSharedPreferences("practice",0).getBoolean("interaction.nativeSounds",true));
        try{account=LocalAccount.load(this);}catch(Exception e){Toast.makeText(this,"Vuelve a vincular tu cuenta local.",Toast.LENGTH_LONG).show();}
        if(saved!=null)guide.restore(saved.getInt("linkGuideStep"));
        else if(getIntent().getBooleanExtra("linkGuide",false))guide.start();
        else if(receiving()){if(account==null)guide.start();else search();}
        else home();
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putInt("linkGuideStep",guide.step);}
    TextView text(LinearLayout parent,String value,int size){
        TextView label=new TextView(this);label.setText(value);label.setTextSize(size);label.setTextColor(dark?0xfff3e9d8:0xff30271c);
        label.setPadding(0,dp(3),0,dp(3));parent.addView(label);return label;
    }
    Button button(LinearLayout parent,String name,Runnable action){
        Button b=new Button(skin.context);
        skin.button(b,skin.soft,skin.line,skin.text,10);
        b.setBackground(skin.fieldBackground());
        b.setTextSize(17);b.setText(name);b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(parent.getOrientation()==1?-1:-2,-2);
        space.setMargins(0,dp(2),dp(4),dp(2));
        parent.addView(b,space);return b;
    }
    void page(String heading,boolean scroll){
        root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(dark?0xff201e1b:0xfffaf5ed);
        setContentView(root);
        Skin.fitTv(root);
        text(root,heading,23).setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        body=new LinearLayout(this);body.setOrientation(1);
        if(scroll){ScrollView box=new ScrollView(this);box.setFocusable(false);box.addView(body);root.addView(box,new LinearLayout.LayoutParams(-1,0,1));}else root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout pageBody=body;
        pageBody.post(()->{
            if(pageBody!=body||pageBody.hasFocus())return;
            for(View control:pageBody.getFocusables(View.FOCUS_FORWARD))
                if(control instanceof Button||control instanceof EditText){control.requestFocus();break;}
        });
    }
    LinearLayout content(){return body;}
    LocalAccount identity(){return account;}
    boolean receiving(){return getIntent().getBooleanExtra("receive",false);}
    void closeGuide(){if(receiving())finish();else home();}
    void home(){
        guide.reset();
        inRoom=false;page("Cuenta y dispositivos",true);
        if(account==null){
            text(body,"Crea una cuenta en tu primer equipo. En los demás, usa su clave para que BMS pueda encontrarlos en la red local.",16);
            button(body,"Vincular a una cuenta",()->form(true));button(body,"Crear cuenta local",()->form(false));
        }else{
            text(body,account.name+"  ·  "+account.device,17);
            button(body,"Usar como receptor",this::search);button(body,"Usar como emisor",this::chooseMode);
            button(body,"Ver clave para vincular otro equipo",this::showKey);
            button(body,"Desvincular este equipo",()->new AlertDialog.Builder(this).setTitle("Desvincular este equipo").setMessage("Podrás vincularlo de nuevo con la clave de la cuenta. Tu biblioteca se conserva.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Desvincular",(d,i)->{LocalAccount.forget(this);account=null;home();}).show());
        }
        button(body,"Tutorial de vinculación",guide::start);
        button(body,"Volver a BMS",this::finish);
    }
    private EditText input(String hint,String value){EditText field=new EditText(this);field.setSingleLine();field.setBackground(skin.fieldBackground());field.setPadding(dp(12),dp(8),dp(12),dp(8));field.setTextColor(skin.text);field.setHint(hint);field.setText(value);body.addView(field);return field;}
    void form(boolean join){
        page(join?"Vincular equipo":"Crear cuenta local",true);
        if(guide.active())guide.formHint(join);
        text(body,"Nombre de la cuenta",15);EditText name=input("Ej. Mi estudio","");
        text(body,"Nombre de este equipo",15);EditText device=input("Ej. Pantalla de la sala",Build.MODEL);
        EditText key=null;if(join){text(body,"Clave del primer equipo",15);key=input("Seis grupos de cuatro caracteres","");key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);}
        final EditText field=key;
        button(body,join?"Vincular":"Crear",()->{try{
            LocalAccount updated=LocalAccount.create(name.getText().toString(),device.getText().toString(),join?field.getText().toString():LocalAccount.newKey());
            updated.save(this);account=updated;
            if(guide.active())guide.credentials();else{home();if(!join)showKey();}
        }catch(Exception e){if(field!=null)field.setError(e.getMessage());else Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}});
        button(body,"Cancelar",()->{if(guide.active())guide.credentials();else home();});
    }
    void showKey(){
        TextView content=new TextView(this);content.setPadding(dp(20),dp(10),dp(20),dp(10));content.setTextIsSelectable(true);content.setTextSize(19);
        content.setText("En el otro equipo, abre «Vincular a una cuenta» e introduce esta clave privada.\n\n"+account.grouped());
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Vincular otro equipo").setView(content).setPositiveButton("Listo",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
    }
    void chooseMode(){
        page("Enviar biblioteca",true);
        button(body,"Transferir biblioteca con archivos",()->host("copy"));text(body,"Añade las pistas, listas y ajustes al otro equipo para usarlos por su cuenta.",15);
        button(body,"Proyectar biblioteca y controlar reproducción",()->host("cast"));text(body,"Elige la pista desde cualquiera de los dos equipos. Se reproduce en el receptor mientras ambos siguen conectados.",15);
        button(body,"Volver",this::home);
    }
    private void waiting(String heading,String line){
        inRoom=true;getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);page(heading,true);notice=text(body,line,16);
        peers=new LinearLayout(this);peers.setOrientation(1);body.addView(peers);button(body,"Cancelar sesión",this::leave);
    }
    void host(String mode){
        waiting(guide.active()?"Tutorial · comprobar la vinculación":"Este equipo es el emisor",guide.active()?"Preparando la comprobación…":"Preparando la biblioteca…");session=new AccountSession(this,account,mode,true,this);session.host();
    }
    void search(){
        waiting(guide.active()?"Tutorial · buscar el primer equipo":"Esperando al equipo emisor",guide.active()?"En la guía del otro equipo, pulsa «Anunciar este equipo». Aquí aparecerá su nombre.":"En tu teléfono Android o tableta, abre BMS, selecciona «Usar como emisor» y elige qué compartir. Los dos equipos deben estar en la misma red.");
        try{AccountDiscovery.NetworkRoute.get(this,null);discovery=new AccountDiscovery(this,account,this);discovery.discover(guide.active());}catch(Exception e){failed(e.getMessage());}
    }
    public void peers(List<AccountDiscovery.Peer> list){
        if(session!=null||!inRoom)return;
        View focused=peers.getFocusedChild();
        Object selected=focused==null?null:focused.getTag();
        peers.removeAllViews();
        for(AccountDiscovery.Peer p:list)button(peers,p.name+"  ·  "+("check".equals(p.mode)?"Comprobar vinculación":"copy".equals(p.mode)?"Importar biblioteca":"Ver proyección"),()->{
            discovery.close();discovery=null;peers.removeAllViews();notice.setText("Conectando con "+p.name+"…");
            session=new AccountSession(this,account,p.mode,false,this);session.join(p);
        }).setTag(p.session);
        if(selected!=null){View same=peers.findViewWithTag(selected);if(same!=null)same.requestFocus();}
    }
    public void verified(AccountSession s,String device){
        if(s!=session||!guide.active())return;
        stopRoom();guide.success(device);
    }
    public void failed(String reason){done(reason);}
    public void advertised(AccountSession s,int port,String pin,String room){
        if(session!=s)return;
        try{discovery=new AccountDiscovery(this,account,this);discovery.advertise(port,s.mode,pin,room);
            if(guide.active())notice.setText("En el tutorial del segundo equipo, pulsa «Buscar el primer equipo» y selecciona «"+account.device+"».");
            else notice.setText("En el otro equipo, elige «Usar como receptor» y selecciona «"+account.device+"».");}
        catch(Exception e){done(e.getMessage());}
    }
    public void status(AccountSession s,String value){if(s==session)notice.setText(value);}
    private ArrayList<Integer> visible(){
        ArrayList<Integer> ids=new ArrayList<>();JSONArray filtered=lists.optJSONArray(group);
        if(group.isEmpty()||filtered==null){for(int i=0;i<tracks.length();i++)ids.add(i);}
        else for(int i=0;i<filtered.length();i++){int id=filtered.optInt(i,-1);if(id>=0&&id<tracks.length())ids.add(id);}
        return ids;
    }
    private String song(int id){JSONObject t=tracks.optJSONObject(id);return t==null?"Elige una pista":t.optString("title");}
    private void select(int id){if(id>=0&&id<tracks.length())command("select",id);}
    private void command(String op,int value){
        if(session==null)return;if(session.sender)session.send(AccountSession.packet(op,value));else if(player!=null)player.command(op,value);
    }
    private void skip(int delta){ArrayList<Integer> ids=visible();if(!ids.isEmpty()){int index=ids.indexOf(current);select(ids.get(index<0?0:Math.floorMod(index+delta,ids.size())));}}
    private void seekProjected(long target){
        if(tracks!=null&&current>=0&&duration>0){
            command("seek",(int)Math.max(0,Math.min(duration,target)));
        }
    }
    public void projection(AccountSession s,JSONArray songs,JSONObject playlists){
        if(s!=session)return;tracks=songs;lists=playlists;current=-1;position=0;duration=0;playing=false;lastError="";group="";bigVideo=false;
        if(Playback.shared!=null&&Playback.shared.engine.playing)Playback.shared.engine.pause();
        if(!s.sender)player=new RoomPlayback(this,s,tracks.length(),m->runOnUiThread(()->{if(s==session)state(m);}));
        media=new MediaSession(this,"BMS proyección");
        media.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){playProjected();}
            @Override public void onPause(){command("pause",0);}
            @Override public void onFastForward(){seekProjected(position+10000L);}
            @Override public void onRewind(){seekProjected(position-10000L);}
            @Override public void onSeekTo(long target){seekProjected(target);}
            @Override public void onSkipToPrevious(){skip(-1);}
            @Override public void onSkipToNext(){skip(1);}
        });
        publishPlayback();
        media.setActive(true);
        screen();
    }
    private void publishPlayback(){
        if(media==null)return;
        media.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|
            PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SKIP_TO_NEXT|
            PlaybackState.ACTION_FAST_FORWARD|PlaybackState.ACTION_REWIND|PlaybackState.ACTION_SEEK_TO)
            .setState(playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,position,playing?1f:0f).build());
    }
    private void playProjected(){
        if(tracks==null)return;
        if(current<0)skip(1);else if(!lastError.isEmpty())select(current);else command("play",0);
    }
    private void toggleProjected(){if(playing)command("pause",0);else playProjected();}
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(tracks!=null){
            Runnable action;
            switch(event.getKeyCode()){
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: action=this::toggleProjected;break;
                case KeyEvent.KEYCODE_MEDIA_PLAY: action=this::playProjected;break;
                case KeyEvent.KEYCODE_MEDIA_PAUSE: action=()->command("pause",0);break;
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: action=()->seekProjected(position+10000L);break;
                case KeyEvent.KEYCODE_MEDIA_REWIND: action=()->seekProjected(position-10000L);break;
                case KeyEvent.KEYCODE_MEDIA_NEXT: action=()->skip(1);break;
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS: action=()->skip(-1);break;
                default:return super.dispatchKeyEvent(event);
            }
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)action.run();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private void screen(){
        page(session.sender?"Control de la proyección":"Biblioteca proyectada · El sonido sale por este televisor",false);video=null;expand=null;
        title=text(body,song(current),18);title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(!session.sender){
            video=new SurfaceView(this);video.setVisibility(View.GONE);body.addView(video,new LinearLayout.LayoutParams(-1,0,1));
            video.getHolder().addCallback(new SurfaceHolder.Callback(){
                public void surfaceCreated(SurfaceHolder h){if(player!=null)player.surface(h.getSurface());}
                public void surfaceChanged(SurfaceHolder h,int format,int w,int height){}
                public void surfaceDestroyed(SurfaceHolder h){if(player!=null)player.surface(null);}
            });
        }
        clock=text(body,"",14);scrub=new SeekBar(skin.context);scrub.setBackground(skin.states(0,0,skin.pressed,10));scrub.setContentDescription("Posición de reproducción");body.addView(scrub);
        scrub.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar v){dragging=true;}
            public void onProgressChanged(SeekBar v,int value,boolean user){if(user&&!dragging)command("seek",value);}
            public void onStopTrackingTouch(SeekBar v){dragging=false;command("seek",v.getProgress());}
        });
        LinearLayout row=new LinearLayout(this);body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        button(row,"Anterior",()->skip(-1));toggle=button(row,"Reproducir",this::toggleProjected);button(row,"Siguiente",()->skip(1));
        if(!session.sender)expand=button(row,"Ampliar video",()->setExpanded(true));
        for(int i=0;i<row.getChildCount();i++){
            LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)row.getChildAt(i).getLayoutParams();
            params.width=0;
            params.weight=1;
        }
        filter=button(body,group.isEmpty()?"Todas las pistas":group,()->{
            ArrayList<String> names=new ArrayList<>();lists.keys().forEachRemaining(names::add);Collections.sort(names,String.CASE_INSENSITIVE_ORDER);names.add(0,"Todas las pistas");
            skin.dialog().setTitle("Listas de la biblioteca").setItems(names.toArray(new String[0]),(d,i)->{group=i==0?"":names.get(i);refreshList();}).show();
        });filter.setVisibility(lists.length()==0?View.GONE:View.VISIBLE);
        library=new ListView(skin.context);
        library.setSelector(skin.states(0,0,skin.pressed,8));
        library.setDrawSelectorOnTop(true);
        body.addView(library,new LinearLayout.LayoutParams(-1,0,1));
        button(body,"Finalizar proyección",this::leave);
        collapse=button(body,"Volver a controles",()->setExpanded(false));
        collapse.setVisibility(View.GONE);
        refreshList();paint();toggle.requestFocus();
    }
    private void refreshList(){
        ArrayList<Integer> ids=visible();
        ArrayList<String> names=new ArrayList<>();
        for(int id:ids)names.add(song(id));
        filter.setText(group.isEmpty()?"Todas las pistas":group);
        library.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,names));
        library.setOnItemClickListener((v,row,i,l)->select(ids.get(i)));
    }
    private void setExpanded(boolean expanded){
        // Keep the same rendering surface while resizing the stage.
        bigVideo=expanded;
        for(int i=0;i<body.getChildCount();i++){
            View child=body.getChildAt(i);
            if(child!=video&&child!=title&&child!=collapse)child.setVisibility(expanded?View.GONE:View.VISIBLE);
        }
        if(!expanded&&lists.length()==0)filter.setVisibility(View.GONE);
        collapse.setVisibility(expanded?View.VISIBLE:View.GONE);
        if(expanded)collapse.requestFocus();
        else if(expand!=null&&expand.isShown())expand.requestFocus();
        else toggle.requestFocus();
    }
    private void paint(){
        title.setText(song(current));
        if(bigVideo){JSONObject item=tracks.optJSONObject(current);if(item!=null&&"video".equals(item.optString("type")))return;setExpanded(false);}
        clock.setText(lastError.isEmpty()?Studio.time(position)+"  /  "+Studio.time(duration):lastError);toggle.setText(playing?"Pausar":"Reproducir");
        if(!dragging){scrub.setMax(Math.max(1,duration));scrub.setProgress(position);}
        if(video!=null){JSONObject t=tracks.optJSONObject(current);int visibility=t!=null&&"video".equals(t.optString("type"))?View.VISIBLE:View.GONE;video.setVisibility(visibility);
            if(visibility==View.GONE&&expand.hasFocus())toggle.requestFocus();
            expand.setVisibility(visibility);}
    }
    private void state(JSONObject msg){
        if(tracks==null)return;int id=msg.optInt("value",-1);if(id!=current||msg.optBoolean("ready"))lastError="";
        current=id;playing=msg.optBoolean("playing");duration=Math.max(0,msg.optInt("duration"));position=Math.max(0,msg.optInt("position"));
        if(msg.has("error"))lastError=msg.optString("error");publishPlayback();paint();
    }
    public void message(AccountSession s,JSONObject msg){
        if(s!=session)return;String op=msg.optString("op");int v=msg.optInt("value");
        if(s.sender){if("state".equals(op))state(msg);}else if(player!=null&&Arrays.asList("select","pause","play","seek").contains(op))player.command(op,v);
    }
    public void result(AccountSession s,String text){if(s==session)done(text);}
    private void done(String text){if(guide.active()){stopRoom();guide.retry(text);return;}stopRoom();home();if(!isFinishing()&&!isDestroyed())skin.dialog().setTitle("Cuenta y dispositivos").setMessage(text).setPositiveButton("Listo",(d,i)->{if(receiving())finish();}).show();}
    private void stopRoom(){
        bigVideo=false;if(media!=null){media.release();media=null;}
        if(discovery!=null){discovery.close();discovery=null;}if(session!=null){session.close();session=null;}
        if(player!=null){player.close();player=null;}tracks=null;inRoom=false;dragging=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void leave(){stopRoom();if(guide.active())guide.roles();else closeGuide();}
    @Override public void onBackPressed(){if(bigVideo){setExpanded(false);return;}
        if(tracks!=null){
            skin.dialog().setTitle("¿Finalizar la proyección?").setNegativeButton("Seguir aquí",null)
                .setPositiveButton("Finalizar",(d,i)->leave()).show();
            return;
        }
        if(inRoom){leave();return;}if(guide.active()){guide.back();return;}super.onBackPressed();}
    @Override protected void onDestroy(){guide.reset();stopRoom();super.onDestroy();}
}
