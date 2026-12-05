package com.beatdocs.bmusic;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.json.*;

public class PanelTrial extends Instrumentation {
    final Bundle results=new Bundle();
    String name="BMS-QA-"+System.currentTimeMillis();File root;File published;
    void check(boolean condition,String why){if(!condition)throw new AssertionError(why);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    Context scope(Context original,String dir){
        File base=new File(root,dir);base.mkdirs();
        return new ContextWrapper(original){
            @Override public File getFilesDir(){return base;}
            @Override public File getExternalFilesDir(String type){return new File(base,"peliculas");}
            @Override public SharedPreferences getSharedPreferences(String key,int mode){return original.getSharedPreferences(name+dir,0);}
        };
    }
    File file(File dir,String name,byte[] data)throws Exception{dir.mkdirs();File f=new File(dir,name);Files.write(f.toPath(),data);return f;}
    Track media(File f,boolean video){Track t=new Track(f.getName(),"Ensayo QA",Uri.fromFile(f));t.video=video;t.document=!video;return t;}
    void download(InetSocketAddress endpoint,String code,File zip)throws Exception{try(Socket s=new Socket()){LibraryLan.download(s,endpoint,code,zip);}}
    public void onStart(){
        Context ctx=getTargetContext();int result=Activity.RESULT_CANCELED;
        try{
            check(!android.os.Process.is64Bit(),"Proceso de 64 bits");
            root=Files.createTempDirectory(ctx.getCacheDir().toPath(),"qa-transfer-").toFile();
            Context a=scope(ctx,"origen"),b=scope(ctx,"destino");
            MidiDocument doc=new MidiDocument();doc.note(0,null,0,240,60,90,0);byte[] midi=doc.encode();
            MidiStorage origin=new MidiStorage(a.getFilesDir()),dest=new MidiStorage(b.getFilesDir());
            origin.save("Piano.mid",midi,false);doc.note(0,null,240,120,72,87,0);byte[] other=doc.encode();dest.save("Piano.mid",other,false);
            Track lyrics=media(file(a.getFilesDir(),"Prueba.lrc","[00:01.00] Cantar".getBytes("UTF-8")),false);
            Track movie=media(file(a.getFilesDir(),"Pantalla.mp4","CONTENEDOR DE PRUEBA".getBytes("UTF-8")),true);
            java.nio.ByteBuffer wave=java.nio.ByteBuffer.allocate(44+16000).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            wave.put("RIFF".getBytes("US-ASCII")).putInt(16036).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(16000);
            while(wave.hasRemaining())wave.putShort((short)(2000*Math.sin(wave.position()*.08)));
            File wav=file(a.getFilesDir(),name+".wav",wave.array());Track audio=new Track("Pista de prueba","QA",Uri.fromFile(wav));audio.folder="Importadas";
            published=new File(Track.importDirectory(),wav.getName());check(!published.exists(),"Colisión con pista previa");
            String list=new JSONObject().put("Práctica",new JSONArray().put(lyrics.reference).put(movie.reference).put(Track.DEMO_ID).put(audio.reference)).toString();
            Map<String,Object> prefs=new HashMap<>();prefs.put("playlists",list);prefs.put("eq.song."+Track.DEMO_ID,"@escena");prefs.put("eq.profile.escena","100 200");prefs.put("eq.enabled."+Track.DEMO_ID,true);
            File archive=new File(root,"salida.zip");LibraryBackup.write(a,archive,Arrays.asList(lyrics,movie,Track.demo(),audio),prefs,true);
            String sha=LibraryBackup.digest(archive);
            Inet4Address ip=(Inet4Address)InetAddress.getByName("127.0.0.1");File received=File.createTempFile("entrada-",".zip",root);
            try(LibraryLan server=new LibraryLan(ip,24)){
                InetSocketAddress addr=LibraryLan.endpoint(server.address());
                Thread serve=new Thread(()->{try{server.send(archive);}catch(Exception e){throw new RuntimeException(e);}});serve.start();
                try{download(addr,server.code.equals("00000000")?"00000001":"00000000",received);throw new AssertionError("Aceptó código incorrecto.");}catch(IOException expected){check(expected.getMessage().contains("código"),expected.toString());}
                download(addr,server.code,received);serve.join(4000);check(!serve.isAlive(),"El enlace quedó activo");
            }
            check(sha.equals(LibraryBackup.digest(received)),"SHA local");results.putString("receptor","SHA-256 íntegro, código incorrecto rechazado y envío de un uso");
            LibraryBackup.restore(b,received);LibraryBackup.restore(b,received);
            check(Arrays.equals(dest.list(false),new String[]{"Piano (2).mid","Piano.mid"}),"Duplicados MIDI: "+Arrays.toString(dest.list(false)));
            check(Arrays.equals(Files.readAllBytes(new File(dest.root,"Piano.mid").toPath()),other),"Reemplazó el MIDI del destino");
            check(Arrays.equals(Files.readAllBytes(new File(dest.root,"Piano (2).mid").toPath()),midi),"Cambió la copia del MIDI");
            File lyric=new File(KaraokeFiles.privateFolder(b),"Prueba.lrc"),video=new File(KaraokeVideo.folder(b),"Pantalla.mp4");
            check(lyric.isFile()&&video.isFile(),"Faltan los multimedia");
            check(published.isFile()&&LibraryBackup.digest(published).equals(LibraryBackup.digest(wav)),"La pista de audio cambió");
            SharedPreferences settings=b.getSharedPreferences("practice",0);
            JSONArray saved=new JSONObject(settings.getString("playlists","{}")).getJSONArray("Práctica");
            check(saved.getString(0).equals(Uri.fromFile(lyric).toString())&&saved.getString(1).equals(Uri.fromFile(video).toString()),"Referencias de lista incorrectas");
            check(saved.getString(3).equals(Uri.fromFile(published).toString()),"Referencia de audio incorrecta");
            check(settings.getBoolean("eq.enabled."+Track.DEMO_ID,false)&&"100 200".equals(settings.getString("eq.song."+Track.DEMO_ID,"")),"Falta EQ");
            results.putString("fusion","Dos importaciones; MIDI homónimo preservado, letras, video, lista con referencias locales y EQ recuperados.");
            File old=new File(root,"anterior.zip");
            try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(old))){z.putNextEntry(new ZipEntry("biblioteca.json"));z.write("{\"bmsBackup\":1,\"tracks\":[],\"lists\":{}}".getBytes("UTF-8"));z.closeEntry();}
            LibraryBackup.restore(b,old);results.putString("formatoAnterior","OK");
            try {
                ai.onnxruntime.OrtEnvironment env=ai.onnxruntime.OrtEnvironment.getEnvironment();
                byte[] bytes;
                try(InputStream in=ctx.getAssets().open("beat_this/beat_this_small0.onnx"); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                    LibraryBackup.transfer(in,out,30000000,null);bytes=out.toByteArray();
                }
                try(ai.onnxruntime.OrtSession.SessionOptions opts=new ai.onnxruntime.OrtSession.SessionOptions()){
                    opts.setIntraOpNumThreads(1);opts.setInterOpNumThreads(1);
                    try(ai.onnxruntime.OrtSession sess=env.createSession(bytes,opts);
                        ai.onnxruntime.OnnxTensor tensor=ai.onnxruntime.OnnxTensor.createTensor(env,java.nio.FloatBuffer.allocate(256*128),new long[]{1,256,128});
                        ai.onnxruntime.OrtSession.Result pred=sess.run(Collections.singletonMap("mel",tensor),Collections.singleton("beat_logits"))){
                        check(((float[][])pred.get(0).getValue())[0].length==256,"Salida ONNX inesperada");
                        results.putString("onnx","Beat This produjo 256 logits");
                    }
                }
            }catch(Exception ex){throw new IOException("ONNX",ex);}
            try{
                org.billthefarmer.mididriver.MidiDriver driver=org.billthefarmer.mididriver.MidiDriver.getInstance();
                boolean[] started={false};driver.setOnMidiStartListener(()->started[0]=true);driver.start();
                try{check(started[0]&&driver.write(new byte[]{(byte)0x90,60,80})&&driver.write(new byte[]{(byte)0x80,60,0}),"Eventos MIDI");}
                finally{if(started[0])driver.stop();driver.setOnMidiStartListener(null);}
                results.putString("midi","Inicio, note-on, note-off y cierre");
            }catch(Exception ex){throw new IOException("MIDI",ex);}
            File engine=AndroidAudioEngine.prepare(ctx);
            File pcm=new File(root,"demo.wav");
            try(InputStream in=ctx.getAssets().open("test_track.wav");OutputStream out=new FileOutputStream(pcm)){
                LibraryBackup.transfer(in,out,30000000L,null);
            }
            String mp3=new File(root,"audio.mp3").getPath();
            for(String[] tool:new String[][]{{"libffmpeg.so","-v","error","-i",pcm.getPath(),"-t","1","-y",mp3},
                    {"libffprobe.so","-v","error","-show_entries","format=duration","-of","csv=p=0",mp3},
                    {"libpython.so","-c","import ssl, yt_dlp; print(ssl.OPENSSL_VERSION)"},{"libqjs.so","-e","print(7)"}}){
                try{
                    ProcessBuilder pb=AndroidAudioEngine.command(ctx,engine,root,tool[0],Arrays.asList(tool).subList(1,tool.length));
                    java.lang.Process p=pb.start();
                    StringBuilder log=new StringBuilder();
                    try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
                        String line;while((line=r.readLine())!=null)if(log.length()<1600)log.append(line).append(" ");
                    }
                    int rc=p.waitFor();check(rc==0,tool[0]+": "+log);results.putString(tool[0],"Salida "+rc+" "+log);
                }catch(Exception ex){throw new IOException(tool[0],ex);}
            }
            // Use the same stereo, 44.1 kHz PCM layout as the separation worker.
            File raw=new File(root,"sample.pcm");
            try(WaveFile.Reader reader=new WaveFile.Reader(WaveFile.open(ctx,Track.demo()));
                OutputStream out=new FileOutputStream(raw)){
                check(reader.channels==2 && reader.rate==44100,"Formato de la demo");
                byte[] samples=new byte[4*44100]; int n=reader.read(samples,44100);
                check(n>0,"Muestra vacía");out.write(samples,0,n*4);
            }
            LocalSeparator separator=new LocalSeparator();
            for(String source:new String[]{"vocals","drums","bass"}){
                File stem=new File(root,source+".pcm");
                separator.estimate(ctx,source,raw,stem,percent->{});
                check(stem.length()==raw.length(),"Duración de "+source);
                results.putString(source,"PCM estéreo, "+stem.length()+" bytes");
            }
            result=Activity.RESULT_OK;
        }catch(Throwable ex){results.putString("error",Log.getStackTraceString(ex));}finally{
            if(published!=null&&published.getName().equals(name+".wav")&&published.isFile()){
                try{ctx.getContentResolver().delete(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"_data = ?",new String[]{published.getPath()});}catch(RuntimeException ignored){}
                published.delete();
            }
            if(root!=null)AndroidAudioEngine.clean(root);ctx.deleteSharedPreferences(name+"origen");ctx.deleteSharedPreferences(name+"destino");
        }
        finish(result,results);
    }
}
