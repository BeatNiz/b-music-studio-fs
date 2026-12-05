package com.beatdocs.bmusic;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;

public class TvControlsTrial extends Instrumentation {
    String port,listName;
    Studio ui;
    Bundle result=new Bundle();
    void check(BooleanSupplier condition,String info){
        long until=SystemClock.elapsedRealtime()+30000;
        do{
            boolean[] ok={false};
            runOnMainSync(()->ok[0]=condition.getAsBoolean());
            if(ok[0])return;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<until);
        runOnMainSync(()->result.putString("estado", "foco="+ui.getCurrentFocus()+" pista="+ui.e.track+" visible="+ui.play.isShown()+" preparado="+ui.e.prepared+" activo="+ui.e.playing+" reloj="+ui.clock.getText()+" pos="+ui.e.pos()+" auto="+ui.e.autoStart)); throw new AssertionError(info);
    }
    void key(int code){sendKeyDownUpSync(code);SystemClock.sleep(300);}
    public void onCreate(Bundle b){super.onCreate(b);port=b.getString("port");listName=b.getString("list");start();}
    public void onStart(){
        int status=Activity.RESULT_CANCELED;
        try{
            Context ctx=getTargetContext();
            ctx.getSharedPreferences("practice",0).edit().putBoolean("guide.invited",true)
                .putString("karaoke.lrc."+Track.DEMO_ID,"[00:00.00]Primera frase\n[00:30.00]Segunda frase").commit();
            setInTouchMode(false);
            ui=(Studio)startActivitySync(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setClass(ctx,Studio.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            check(()->ui.desk.tabLibrary.isFocused(),"Foco inicial en Biblioteca");
            key(KeyEvent.KEYCODE_DPAD_RIGHT);
            check(()->ui.desk.tabPlayer.isFocused(),"Flecha derecha a Reproductor");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(()->ui.play.isFocused(),"Entrada al transporte con OK");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(()->ui.e.prepared && ui.e.playing && ui.e.pos()>0,"Reproducción de la demo");
            key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            check(()->!ui.e.playing,"Pausa");
            int[] pos={0};
            runOnMainSync(()->pos[0]=ui.e.pos());
            key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD);
            check(()->ui.e.pos()>=pos[0]+9000,"Avance de diez segundos");
            runOnMainSync(()->{ui.seek.requestFocus();pos[0]=ui.e.pos();});
            key(KeyEvent.KEYCODE_DPAD_RIGHT);
            check(()->ui.e.pos()>pos[0]+500,"La barra cambia la posición del motor");
            result.putString("reproductor","Foco, flecha, OK, demo, pausa, avance 10 s y búsqueda en la barra");
            runOnMainSync(()->ui.desk.tabPlayer.requestFocus());
            key(KeyEvent.KEYCODE_DPAD_RIGHT);
            check(()->ui.desk.karaoke.isFocused(),"Foco en Karaoke");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(()->ui.karaoke.panel!=null && ui.karaoke.transport.play.isFocused(),"Ensayo y foco de Karaoke");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(()->ui.karaoke.stage!=null && ui.karaoke.stage.window.isShowing()&&ui.e.playing,"Escenario en reproducción");
            key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            check(()->!ui.e.playing,"Pausa del escenario");
            key(KeyEvent.KEYCODE_MEDIA_NEXT);
            check(()->ui.e.pos()>=29900 && ui.karaoke.current.getText().toString().contains("Segunda frase"),"Salto a frase sincronizada");
            key(KeyEvent.KEYCODE_BACK);
            check(()->ui.karaoke.stage==null && ui.karaoke.transport.play.isFocused(),"Atrás al ensayo");
            key(KeyEvent.KEYCODE_BACK);
            check(()->ui.karaoke.panel==null,"Atrás al reproductor");
            result.putString("karaoke","Ensayo, escenario, pausa, salto de frase LRC y dos pasos de Atrás");
            runOnMainSync(()->ui.desk.tabLibrary.requestFocus());
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(()->ui.list.isFocused(),"Entrada en la lista");
            runOnMainSync(()->ui.desk.importSong.requestFocus());
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(()->!ui.popups.isEmpty(),"Menú de red local");
            key(KeyEvent.KEYCODE_DPAD_DOWN);
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check(()->!ui.popups.isEmpty()&& ui.popups.get(ui.popups.size()-1).getCurrentFocus() instanceof EditText,"Formulario de recepción");
            if(port!=null)runOnMainSync(()->((EditText)ui.popups.get(ui.popups.size()-1).getCurrentFocus()).setText("10.0.2.2:"+port));
            key(KeyEvent.KEYCODE_DPAD_DOWN);
            check(()->{View v=ui.popups.get(ui.popups.size()-1).getCurrentFocus();return v instanceof EditText&&"Código de ocho dígitos".contentEquals(((EditText)v).getHint());},"Dirección a código");
            if(port!=null)runOnMainSync(()->((EditText)ui.popups.get(ui.popups.size()-1).getCurrentFocus()).setText("82736145"));
            key(KeyEvent.KEYCODE_DPAD_DOWN);
            check(()->{View v=ui.popups.get(ui.popups.size()-1).getCurrentFocus();return v instanceof Button && "Recibir e importar".contentEquals(((Button)v).getText());},"Código a recibir");
            result.putString("red","Biblioteca, menú de red y recorrido dirección, código, recibir");
            if(port!=null){
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                check(()->ui.prefs.getString("playlists","").contains(listName),"Restauración desde el servidor local de la PC");
                result.putString("pc","Lista transferida desde la PC por Wi-Fi virtual mediante el formulario");
            }
            status=Activity.RESULT_OK;
        }catch(Throwable ex){result.putString("error",Log.getStackTraceString(ex));}
        finish(status,result);
    }
}
