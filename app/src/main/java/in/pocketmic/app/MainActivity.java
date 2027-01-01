package in.pocketmic.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

public final class MainActivity extends Activity {
    private static final int BG=0xff10131c, CARD=0xff1b2230, TEXT=0xfff3f6fa,
        MUTED=0xffa4b2c3, MINT=0xff70e2bc, AMBER=0xffffcb85;
    private final Handler main = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private final ArrayList<AudioDeviceInfo> outputs = new ArrayList<>();
    private Spinner speaker;
    private TextView status, gainValue, routeText, micLabel;
    private Button start, refresh;
    private SeekBar gainBar;
    private Meter meter;
    private volatile float gain=.10f;
    private volatile boolean running;
    private volatile int activeId=-1;
    private Thread worker;
    private AudioFocusRequest focus;
    private boolean visible, destroyed;
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { updateDevices(); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) {
            for (AudioDeviceInfo removed : d) {
                if (running && removed.getId()==activeId) stop("Speaker disconnected");
            }
            updateDevices();
        }
    };
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        createUi();
        audio.registerAudioDeviceCallback(devices, main);
    }
    @Override protected void onStart() { super.onStart(); visible=true; updateDevices(); }
    @Override protected void onStop() {
        visible=false; stop("Mic stopped"); super.onStop();
    }
    @Override protected void onDestroy() {
        destroyed=true; stop("Mic stopped"); audio.unregisterAudioDeviceCallback(devices);
        super.onDestroy();
    }
    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius)); return g;
    }
    private TextView text(String t, float size, int color, boolean bold) {
        TextView v=new TextView(this); v.setText(t); v.setTextSize(size); v.setTextColor(color);
        if(bold) v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    private void add(LinearLayout p, View v, int top) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(top); p.addView(v,lp);
    }
    private Button button(String label, int color, int fg) {
        Button b=new Button(this); b.setAllCaps(false); b.setText(label); b.setTextColor(fg);
        b.setTextSize(15); b.setMinHeight(dp(48)); b.setBackground(rounded(color,14));
        return b;
    }
    private void createUi() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22),dp(22),dp(22),dp(24));
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        // Android 15 edge-to-edge: reserve system bar insets.
        root.setOnApplyWindowInsetsListener((v,i)->{
            int t,b;
            if(Build.VERSION.SDK_INT>=30) {
                android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars());
                t=in.top; b=in.bottom;
            } else { t=i.getSystemWindowInsetTop(); b=i.getSystemWindowInsetBottom(); }
            v.setPadding(dp(22),dp(16)+t,dp(22),dp(20)+b); return i;
        });
        setContentView(scroll);
        add(root,text("Pocket Mic",32,TEXT,true),0);
        add(root,text("Your phone. Your microphone.",15,MUTED,false),4);

        LinearLayout panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(14),dp(16),dp(16)); panel.setBackground(rounded(CARD,18));
        add(root,panel,24);
        add(panel,text("Bluetooth output",14,MINT,true),0);
        speaker=new Spinner(this); speaker.setPopupBackgroundDrawable(rounded(CARD,8));
        add(panel,speaker,6);
        routeText=text("Connect a Bluetooth speaker first",13,MUTED,false); add(panel,routeText,8);
        LinearLayout actions=new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
        Button settings=button("Bluetooth settings",0xff303c4b,TEXT);
        refresh=button("Refresh",0xff303c4b,TEXT);
        actions.addView(settings,new LinearLayout.LayoutParams(0,dp(46),2));
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,dp(46),1); rp.leftMargin=dp(8); actions.addView(refresh,rp);
        add(panel,actions,12);
        settings.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        refresh.setOnClickListener(v->updateDevices());

        meter=new Meter(this);
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,dp(186)); mp.topMargin=dp(18); root.addView(meter,mp);
        status=text("Ready",19,TEXT,true); status.setGravity(Gravity.CENTER); add(root,status,0);
        micLabel=text("Phone microphone • live audio only",13,MUTED,false);
        micLabel.setGravity(Gravity.CENTER); add(root,micLabel,6);
        start=button("Start Mic",MINT,BG); add(root,start,18);
        start.setOnClickListener(v->{
            if(running) {stop("Mic stopped"); return;}
            if(worker!=null) return;
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1); return;
            }
            startMic();
        });

        LinearLayout mix=new LinearLayout(this); mix.setOrientation(LinearLayout.VERTICAL);
        mix.setBackground(rounded(CARD,18)); mix.setPadding(dp(16),dp(14),dp(16),dp(12)); add(root,mix,18);
        LinearLayout header=new LinearLayout(this); header.setOrientation(LinearLayout.HORIZONTAL);
        TextView gainName=text("Mic output level",15,TEXT,true); header.addView(gainName,new LinearLayout.LayoutParams(0,-2,1));
        gainValue=text("10%",15,MINT,true); header.addView(gainValue); add(mix,header,0);
        gainBar=new SeekBar(this); gainBar.setMax(60); gainBar.setProgress(10);
        gainBar.setProgressTintList(ColorStateList.valueOf(MINT)); gainBar.setThumbTintList(ColorStateList.valueOf(MINT));
        add(mix,gainBar,5);
        gainBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean u){gain=p/100f;gainValue.setText(p+"%");}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        add(root,text("Feedback protection is on. Hold the phone away from the speaker; lower its media volume before starting. Protection may also stop a sustained whistle or sung note.",13,AMBER,false),18);
    }
    private static boolean bluetooth(AudioDeviceInfo d) {
        if(d==null)return false;
        int t=d.getType();
        return t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT>=31 && (t==AudioDeviceInfo.TYPE_BLE_SPEAKER||t==AudioDeviceInfo.TYPE_BLE_HEADSET));
    }
    private AudioDeviceInfo builtIn() {
        for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS))
            if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC)return d;
        return null;
    }
    private void updateDevices() {
        if(destroyed || speaker==null)return;
        int selected=-1;
        int index=speaker.getSelectedItemPosition();
        if(index>=0 && index<outputs.size())selected=outputs.get(index).getId();
        outputs.clear();
        ArrayList<String> labels=new ArrayList<>(); int newIndex=0;
        for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if(!bluetooth(d))continue;
            if(d.getId()==selected)newIndex=outputs.size();
            outputs.add(d);
            labels.add(d.getProductName().toString());
        }
        if(outputs.isEmpty()) labels.add("No Bluetooth media output");
        ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,labels) {
            @Override public View getView(int p,View v,android.view.ViewGroup parent) {
                View view=super.getView(p,v,parent); ((TextView)view).setTextColor(TEXT); return view;
            }
            @Override public View getDropDownView(int p,View v,android.view.ViewGroup parent) {
                View view=super.getDropDownView(p,v,parent); ((TextView)view).setTextColor(TEXT); view.setBackgroundColor(CARD); return view;
            }
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); speaker.setAdapter(a);
        speaker.setSelection(newIndex);
        speaker.setEnabled(worker==null && !outputs.isEmpty());
        if(worker==null) {
            routeText.setText(outputs.isEmpty()?"Pair and connect a speaker with Media audio enabled":"Bluetooth media output available");
            start.setEnabled(!outputs.isEmpty());
            status.setText(outputs.isEmpty()?"Connect a speaker":"Ready");
        }
    }
    @Override public void onRequestPermissionsResult(int request,String[] p,int[] grants) {
        super.onRequestPermissionsResult(request,p,grants);
        if(request==1 && grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED && visible)startMic();
        else if(request==1)status.setText("Microphone permission required");
    }
    private void startMic() {
        if(!visible || worker!=null)return;
        int idx=speaker.getSelectedItemPosition();
        if(idx<0||idx>=outputs.size()){status.setText("Connect a Bluetooth speaker");return;}
        AudioDeviceInfo target=outputs.get(idx), mic=builtIn();
        if(mic==null){status.setText("Phone microphone unavailable");return;}
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{
                if(change<0)stop("Audio focus lost");
            },main).build();
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focus=null; status.setText("Audio output is busy");return;
        }
        gain=Math.min(gain,.10f); gainBar.setProgress(Math.round(gain*100));
        running=true; activeId=target.getId(); speaker.setEnabled(false);
        start.setText("Stop Mic"); status.setText("Connecting audio…");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker=new Thread(()->runAudio(target,mic,attrs),"PocketMic-Audio");
        worker.start();
    }
    private boolean routeOK(AudioTrack track,AudioRecord record,int target) {
        AudioDeviceInfo out=track.getRoutedDevice(), in=record.getRoutedDevice();
        return out!=null && out.getId()==target && bluetooth(out) &&
            in!=null && in.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC;
    }
    private void runAudio(AudioDeviceInfo target,AudioDeviceInfo mic,AudioAttributes attrs) {
        AudioTrack track=null; AudioRecord record=null; String result="Mic stopped";
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
            int rate=48000;
            int rb=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            int tb=AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(rb<=0||tb<=0)throw new IllegalStateException("Audio format unavailable");
            AudioFormat in=new AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
            AudioFormat out=new AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
            record=new AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC).setAudioFormat(in)
                .setBufferSizeInBytes(Math.max(rb,3840)).build();
            track=new AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(out)
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(tb,3840)).build();
            if(record.getState()!=AudioRecord.STATE_INITIALIZED||track.getState()!=AudioTrack.STATE_INITIALIZED)
                throw new IllegalStateException("Audio initialization failed");
            if(!record.setPreferredDevice(mic)||!track.setPreferredDevice(target))
                throw new IllegalStateException("Requested audio route unavailable");
            record.startRecording(); track.play();
            short[] samples=new short[480], silence=new short[480];
            long deadline=SystemClock.elapsedRealtime()+2500;
            while(running && !routeOK(track,record,target.getId()) && SystemClock.elapsedRealtime()<deadline) {
                int n=record.read(samples,0,samples.length,AudioRecord.READ_BLOCKING);
                if(n<0)throw new IllegalStateException("Microphone read failed");
                if(track.write(silence,0,silence.length,AudioTrack.WRITE_BLOCKING)<0)
                    throw new IllegalStateException("Speaker write failed");
            }
            if(running && !routeOK(track,record,target.getId()))
                throw new IllegalStateException("Bluetooth route not confirmed");
            if(running)main.post(()->{if(running&&!destroyed){status.setText("LIVE");routeText.setText("Playing to "+target.getProductName());meter.setLive(true);}});
            long last=0;
            FeedbackGuard guard=new FeedbackGuard();
            boolean lastDuck=false;
            while(running) {
                int count=record.read(samples,0,samples.length,AudioRecord.READ_BLOCKING);
                if(count<0)throw new IllegalStateException("Microphone read failed");
                if(count==0)continue;
                if(!running)break;
                if(!routeOK(track,record,target.getId()))throw new IllegalStateException("Audio route changed • stopped");
                float level=guard.process(samples,count,gain);
                if(guard.isTripped()){
                    result="Feedback protection • mic stopped";
                    break;
                }
                boolean ducking=guard.isDucking();
                if(ducking!=lastDuck){
                    lastDuck=ducking;
                    main.post(()->{if(running&&!destroyed)status.setText(ducking?"Reducing feedback…":"LIVE");});
                }
                for(int offset=0;offset<count&&running;) {
                    if(!routeOK(track,record,target.getId()))throw new IllegalStateException("Audio route changed • stopped");
                    int written=track.write(samples,offset,count-offset,AudioTrack.WRITE_BLOCKING);
                    if(written<=0)throw new IllegalStateException("Speaker write failed");
                    offset+=written;
                }
                long now=SystemClock.elapsedRealtime();
                if(now-last>=65){last=now;main.post(()->{if(running&&!destroyed)meter.setLevel(level);});}
            }
        } catch(Exception e) { if(running)result=e.getMessage()==null?"Audio could not start":e.getMessage(); }
        finally {
            running=false;
            if(track!=null){try{track.pause();track.flush();}catch(Exception ignored){}track.release();}
            if(record!=null){try{record.stop();}catch(Exception ignored){}record.release();}
            String msg=result; main.post(()->finishAudio(msg));
        }
    }
    private String requestedStop;
    private void stop(String msg) {
        if(worker==null)return;
        requestedStop=msg; running=false;
        if(!destroyed){status.setText("Stopping…"); start.setEnabled(false);}
    }
    private void finishAudio(String msg) {
        worker=null; activeId=-1;
        if(focus!=null){audio.abandonAudioFocusRequest(focus);focus=null;}
        if(destroyed)return;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        start.setText("Start Mic"); meter.setLive(false); updateDevices();
        status.setText(requestedStop!=null?requestedStop:msg); requestedStop=null;
    }
    private final class Meter extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean live; private float level;
        Meter(android.content.Context c){super(c);setContentDescription("Microphone level");}
        void setLive(boolean value){live=value;level=0;invalidate();}
        void setLevel(float value){level=value;invalidate();}
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c); float x=getWidth()/2f,y=getHeight()/2f,r=dp(68);
            p.setStyle(Paint.Style.FILL); p.setColor(live?0xff1d3c36:0xff253344); c.drawCircle(x,y,r,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(3));p.setColor(live?MINT:0xff46556a);
            c.drawCircle(x,y,r+dp(9),p);p.setStrokeCap(Paint.Cap.ROUND);
            if(live){p.setStrokeWidth(dp(5)); c.drawArc(x-r-dp(9),y-r-dp(9),x+r+dp(9),y+r+dp(9),-90,Math.max(3,360*Math.min(1,level*3)),false,p);}
            p.setStyle(Paint.Style.FILL);p.setColor(live?MINT:MUTED);
            c.drawRoundRect(x-dp(11),y-dp(29),x+dp(11),y+dp(8),dp(11),dp(11),p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(3.5f));c.drawArc(x-dp(21),y-dp(23),x+dp(21),y+dp(22),0,180,false,p);
            c.drawLine(x,y+dp(22),x,y+dp(34),p);c.drawLine(x-dp(9),y+dp(34),x+dp(9),y+dp(34),p);
            p.setStyle(Paint.Style.FILL);
        }
    }
}
