package in.pocketmic.app;
import java.util.Random;
public final class FeedbackGuardTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static short[] tone(int block,double freq,double amplitude) {
        short[] data=new short[480];
        for(int i=0;i<data.length;i++)data[i]=(short)(32767*amplitude*Math.sin(2*Math.PI*freq*(block*480+i)/48000));
        return data;
    }
    public static void main(String[] args){
        // A persistent narrowband tone must be attenuated then stopped.
        for(double frequency:new double[]{500,1300,2555,4100,7800}){
            FeedbackGuard f=new FeedbackGuard();boolean duck=false;
            for(int i=0;i<30&&!f.isTripped();i++){
                short[] data=tone(i,frequency,.18);
                f.process(data,data.length,.20f);
                duck|=f.isDucking();
                if(f.isTripped())for(short s:data)check(s==0,"trip output not zero");
            }
            check(duck&&f.isTripped(),"sustained tone not stopped: "+frequency);
        }
        FeedbackGuard n=new FeedbackGuard(); Random random=new Random(100);
        for(int j=0;j<200;j++){
            short[] data=new short[480];
            for(int i=0;i<data.length;i++)data[i]=(short)(random.nextInt(5001)-2500);
            n.process(data,data.length,.60f);
            for(short s:data)check(Math.abs((int)s)<=16384,"limiter");
        }
        check(!n.isTripped(),"noise false alarm");
        FeedbackGuard speech=new FeedbackGuard();
        for(int j=0;j<100;j++){
            short[] data=new short[480];
            for(int i=0;i<data.length;i++){
                double x=(j*480+i)/48000.0;
                data[i]=(short)(5000*Math.sin(2*Math.PI*300*x)+5000*Math.sin(2*Math.PI*600*x)+5000*Math.sin(2*Math.PI*900*x));
            }
            speech.process(data,data.length,.25f);
        }
        check(!speech.isTripped(),"harmonic speech-like false alarm");
        FeedbackGuard silence=new FeedbackGuard();
        short[] data=new short[480]; silence.process(data,data.length,.4f);
        check(!silence.isTripped(),"silence false alarm");
        System.out.println("Feedback guard tests PASS");
    }
}
