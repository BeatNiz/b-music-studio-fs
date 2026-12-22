package com.beatdocs.bmusic;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Load the compressed model from the base APK into one direct ONNX input buffer. */
final class AudioModel {
    static ByteBuffer read(String apk,String asset)throws IOException{
        try(ZipFile zip=new ZipFile(apk)){
            ZipEntry entry=zip.getEntry("assets/"+asset);
            if(entry==null||entry.getSize()<=0||entry.getSize()>Integer.MAX_VALUE)
                throw new IOException("Modelo de audio no disponible.");
            ByteBuffer model=ByteBuffer.allocateDirect((int)entry.getSize());
            try(InputStream in=zip.getInputStream(entry)){
                byte[] block=new byte[65536];
                int count;
                while((count=in.read(block))!=-1){
                    if(count>model.remaining())throw new IOException("Tamaño de modelo incorrecto.");
                    model.put(block,0,count);
                }
            }
            if(model.hasRemaining())throw new IOException("Modelo de audio incompleto.");
            model.flip();
            return model;
        }
    }
}
