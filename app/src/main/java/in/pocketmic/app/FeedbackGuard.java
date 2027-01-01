package in.pocketmic.app;

import java.util.Arrays;

/** Per-session feedback guard; a conservative detector, not acoustic echo cancellation. */
final class FeedbackGuard {
    static final int N=1024, RATE=48000;
    // 170 Hz high-pass; gate thresholds are relative to full scale.
    private static final float ALPHA=(float)Math.exp(-2*Math.PI*170/RATE);
    private final float[] frame=new float[N];
    private final double[] re=new double[N], im=new double[N], window=new double[N];
    private int at, stable, lastPeak=-100, loudFrames;
    private float prevIn, prevOut, envelope, gainEnvelope, duck=1f;
    private boolean tripped;

    FeedbackGuard() {
        for(int i=0;i<N;i++)window[i]=.5-.5*Math.cos(2*Math.PI*i/(N-1));
    }
    boolean isTripped(){return tripped;}
    boolean isDucking(){return duck<.99f;}
    float process(short[] pcm,int count,float userGain) {
        userGain=Math.max(0f,Math.min(.60f,userGain));
        double energy=0;
        for(int i=0;i<count;i++) {
            float input=pcm[i]/32768f;
            float filtered=ALPHA*(prevOut+input-prevIn);
            prevIn=input; prevOut=filtered;
            energy+=filtered*filtered;
            frame[at++]=filtered;
            if(at==N){analyse();at=0;}
            float a=Math.abs(filtered);
            float coefficient=a>envelope?.04f:.0015f;
            envelope+=coefficient*(a-envelope);
            // Gentle noise gate rather than an abrupt on/off switch.
            float gate=Math.max(0f,Math.min(1f,(envelope-.003f)/.009f));
            float desired=tripped?0f:userGain*gate*duck;
            gainEnvelope+=(desired-gainEnvelope)*(desired<gainEnvelope?.06f:.005f);
            float output=tripped?0f:filtered*gainEnvelope;
            output=Math.max(-.50f,Math.min(.50f,output));
            pcm[i]=(short)Math.round(output*32767f);
        }
        // Never forward part of a chunk in which a trip was detected.
        if(tripped)Arrays.fill(pcm,0,count,(short)0);
        return count==0?0:(float)Math.sqrt(energy/count);
    }
    private void analyse() {
        if(tripped)return;
        double energy=0;
        for(int i=0;i<N;i++){energy+=frame[i]*frame[i];re[i]=frame[i]*window[i];im[i]=0;}
        double rms=Math.sqrt(energy/N);
        if(rms>.50)loudFrames++;else loudFrames=0;
        // Sustained very loud mic input: stop even if broadband.
        if(loudFrames>=3){tripped=true;duck=0;return;}
        if(rms<.020){stable=0;lastPeak=-100;duck=Math.min(1f,duck+.08f);return;}
        fft();
        // Assess the most prominent narrowband peak in the voice/squeal range.
        int low=5, high=190, peak=low;
        double total=0,best=-1;
        for(int i=3;i<N/2;i++) {
            double power=re[i]*re[i]+im[i]*im[i]; total+=power;
            if(i>=low&&i<=high&&power>best){best=power;peak=i;}
        }
        double around=0;
        for(int i=peak-1;i<=peak+1;i++)around+=re[i]*re[i]+im[i]*im[i];
        boolean tonal=total>1e-12 && around/total>.69;
        if(tonal) {
            stable=Math.abs(peak-lastPeak)<=1?stable+1:1;
            lastPeak=peak;
            if(stable>=2)duck=.20f; // intervene before the howl grows
            if(stable>=5){tripped=true;duck=0;}
        } else {
            stable=0;lastPeak=-100;duck=Math.min(1f,duck+.08f);
        }
    }
    private void fft() {
        for(int i=1,j=0;i<N;i++) {
            int bit=N>>1;
            for(; (j&bit)!=0;bit>>=1)j^=bit;
            j^=bit;
            if(i<j){double t=re[i];re[i]=re[j];re[j]=t;}
        }
        for(int len=2;len<=N;len<<=1) {
            double angle=-2*Math.PI/len, cos=Math.cos(angle), sin=Math.sin(angle);
            for(int i=0;i<N;i+=len) {
                double wr=1,wi=0;
                for(int j=0;j<len/2;j++) {
                    int u=i+j,v=u+len/2;
                    double vr=re[v]*wr-im[v]*wi,vi=re[v]*wi+im[v]*wr;
                    re[v]=re[u]-vr;im[v]=im[u]-vi;re[u]+=vr;im[u]+=vi;
                    double nxt=wr*cos-wi*sin;wi=wr*sin+wi*cos;wr=nxt;
                }
            }
        }
    }
}
