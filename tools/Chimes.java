import javax.sound.sampled.*;
import java.io.*;

/** Original short bell and mallet cues. Run with java tools/Chimes.java. */
class Chimes {
    static void cue(String name, double decay, double interval, int... pitches) throws IOException {
        int rate=44100;
        int samples=(int)(rate*(decay+interval*(pitches.length-1)));
        byte[] data=new byte[samples*2];
        for(int i=0;i<samples;i++){
            double signal=0;
            for(int j=0;j<pitches.length;j++){
                double t=(double)i/rate-interval*j;
                if(t<0 || t>decay) continue;
                double a=2*Math.PI*pitches[j]*t;
                double shape=Math.min(1,t*320)*Math.exp(-6*t/decay)*(1-t/decay);
                signal+=shape*(Math.sin(a)+.42*Math.sin(2.01*a)+.14*Math.sin(3.92*a));
            }
            int v=(int)(signal*8300);
            data[2*i]=(byte)v;
            data[2*i+1]=(byte)(v>>8);
        }
        AudioFormat fmt=new AudioFormat(rate,16,1,true,false);
        try(var stream=new AudioInputStream(new ByteArrayInputStream(data),fmt,samples)){
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE,new File("assets/sound/"+name+".wav"));
        }
    }

    public static void main(String[] args) throws IOException {
        new File("assets/sound").mkdirs();
        cue("tap",.085,0,392);
        cue("stone",.24,.08,110,165);
        cue("offering",1.2,.14,294,440,587,740);
        cue("ascent",1.95,.18,294,370,440,587,740,880,1175);
    }
}
