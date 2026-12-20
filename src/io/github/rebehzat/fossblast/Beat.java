package io.github.rebehzat.fossblast;

import android.content.Context;
import android.content.res.Resources;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import java.io.DataInputStream;
import java.io.IOException;

/** The sample clock drives decoration only. No game decision reads it. */
final class Beat {
    private static final int RATE=32000, FRAMES=8*RATE, QUARTER=RATE/2;
    private static final AudioAttributes ATTRS=new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final AudioManager manager;
    private final Resources resources;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Chimes chimes;
    private AudioTrack track;
    private AudioFocusRequest request;
    private int generation;
    private boolean wanted,loading,closed,interrupted;

    Beat(Context context,Chimes chimes) {
        this.chimes=chimes;
        manager=context.getSystemService(AudioManager.class);
        resources=context.getApplicationContext().getResources();
    }

    private AudioTrack prepare() {
        AudioTrack out=null;
        try (DataInputStream in=new DataInputStream(resources.openRawResource(R.raw.beat))) {
            byte[] data=new byte[FRAMES*2];
            in.readFully(data);
            AudioFormat format=new AudioFormat.Builder().setSampleRate(RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build();
            out=new AudioTrack.Builder().setAudioAttributes(ATTRS).setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.length).build();
            if (out.write(data,0,data.length)==data.length &&
                    out.setLoopPoints(0,FRAMES,-1)==AudioTrack.SUCCESS &&
                    out.setVolume(.21f)==AudioTrack.SUCCESS) return out;
        } catch (IOException | RuntimeException unavailable) {
            // Game input and independent cues still work without a music output.
        }
        if (out!=null) out.release();
        return null;
    }

    void enable(boolean on) {
        if (closed || on==wanted) return;
        wanted=on;
        interrupted=false;
        if (!on) {
            pause();
            abandon();
        } else if (track!=null) {
            requestFocus();
        } else if (!loading) {
            loading=true;
            new Thread(()->{
                AudioTrack prepared=prepare();
                main.post(()->{
                    loading=false;
                    if (closed) {
                        if (prepared!=null) prepared.release();
                        return;
                    }
                    track=prepared;
                    if (wanted && track!=null) requestFocus();
                });
            },"FOSSBlast beat").start();
        }
    }

    private void requestFocus() {
        // Each listener belongs to one request. A late gain cannot restart a paused game.
        int current=++generation;
        AudioManager.OnAudioFocusChangeListener listener=change->{
            if (current==generation) focusChanged(change);
        };
        request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(ATTRS).setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(listener,main).build();
        if (manager.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focusChanged(AudioManager.AUDIOFOCUS_GAIN);
        } else {
            request=null;
            interrupted=true;
        }
    }

    void focusChanged(int change) {
        if (!wanted || request==null || closed) return;
        interrupted=change!=AudioManager.AUDIOFOCUS_GAIN;
        if (interrupted) {
            chimes.hush();
            pause();
            if (change==AudioManager.AUDIOFOCUS_LOSS) abandon();
        } else if (!playing()) {
            try { track.play(); }
            catch (IllegalStateException unavailable) { abandon(); }
        }
    }

    private void abandon() {
        AudioFocusRequest old=request;
        request=null;
        if (old!=null) manager.abandonAudioFocusRequest(old);
    }

    private void pause() {
        if (playing()) track.pause();
    }

    boolean playing() { return track!=null && track.getPlayState()==AudioTrack.PLAYSTATE_PLAYING; }
    boolean interrupted() { return interrupted; }
    boolean released() { return closed && request==null && track==null; }

    long position() { return track==null ? 0 : track.getPlaybackHeadPosition() & 0xffffffffL; }

    float phase(long now) {
        return playing() ? (position()%QUARTER)/(float)QUARTER : (now%500)/500f;
    }

    void close() {
        enable(false);
        closed=true;
        if (track!=null) { track.release(); track=null; }
    }
}
