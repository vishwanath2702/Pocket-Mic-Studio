package in.pocketmic.app;
public class SignalTest {
    public static void main(String[] args) {
        short[] data={32767,-32768,10000,-10000};
        float level=Signal.process(data,4,.2f);
        if(data[0]!=6553 || data[1]!=-6554 || data[2]!=2000 ||
           data[3]!=-2000 || level<.7f || level>.8f)throw new AssertionError("gain/RMS");
        short[] mute={32000,-32000};Signal.process(mute,2,0);
        if(mute[0]!=0||mute[1]!=0)throw new AssertionError("mute");
        short[] max={32767,-32768};Signal.process(max,2,2);
        if(max[0]!=32767||max[1]!=-32768)throw new AssertionError("clamp");
        if(Signal.process(new short[0],0,1)!=0)throw new AssertionError("empty");
        System.out.println("Signal tests PASS");
    }
}
