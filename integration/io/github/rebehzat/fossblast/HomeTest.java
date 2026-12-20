package io.github.rebehzat.fossblast;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Launch the real Home activity mid-drag, then return to the same task. */
public final class HomeTest extends Instrumentation {
    GameActivity activity;
    GameView view;
    private volatile int pauses, resumes;
    private long started;

    private String phase;
    private boolean restore;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        phase=args==null ? "" : args.getString("phase","");
        restore="restore".equals(phase);
        start();
    }

    @Override public void callActivityOnPause(Activity a) {
        super.callActivityOnPause(a);
        if (a instanceof GameActivity) pauses++;
    }

    @Override public void callActivityOnResume(Activity a) {
        super.callActivityOnResume(a);
        if (a instanceof GameActivity) resumes++;
    }

    void check(boolean pass,String what) {
        if (!pass) throw new AssertionError(what);
    }

    void ui(Runnable test) {
        AtomicReference<Throwable> failure=new AtomicReference<>();
        runOnMainSync(()->{
            try { test.run(); } catch (Throwable t) { failure.set(t); }
        });
        if (failure.get()!=null) throw new AssertionError(failure.get());
    }

    private void await(BooleanSupplier done,String what) {
        long end=SystemClock.uptimeMillis()+90000;
        while (SystemClock.uptimeMillis()<end) {
            boolean[] ready={false};
            ui(()->ready[0]=done.getAsBoolean());
            if (ready[0]) return;
            SystemClock.sleep(60);
        }
        throw new AssertionError("Timed out waiting for "+what);
    }

    void launch() {
        activity=(GameActivity)startActivitySync(new Intent(getTargetContext(),GameActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        view=activity.view;
        await(()->view.unit>0 && activity.hasWindowFocus(),"first focus");
        ui(()->{
            check(view.getChildCount()>0,"missing controls");
            for (int i=0;i<view.getChildCount();i++) {
                View action=view.getChildAt(i);
                check(action.getWidth()>0 && action.getHeight()>0,
                        "empty hit box on launch: "+action.getContentDescription());
            }
        });
    }

    private void tapAt(float x,float y) {
        ui(()->{
            touch(MotionEvent.ACTION_DOWN,x,y);
            touch(MotionEvent.ACTION_UP,x,y);
        });
    }

    // Route the whole stream through the activity's actual decor and view hierarchy.
    void touch(int action,float x,float y) {
        int[] loc=new int[2];
        view.getLocationInWindow(loc);
        long now=SystemClock.uptimeMillis();
        if (action==MotionEvent.ACTION_DOWN) started=now;
        MotionEvent e=MotionEvent.obtain(started,now,action,
                loc[0]+view.left+x*view.unit,loc[1]+view.top+y*view.unit,0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try { activity.dispatchTouchEvent(e); } finally { e.recycle(); }
    }

    void interruptDrag() {
        Game g=view.game;
        int target=-1;
        for (int i=0;i<192;i++) if (g.fits(i/64,i%8,i%64/8)) { target=i; break; }
        check(target>=0,"need a playable board");
        int slot=target/64;
        Pieces.Shape shape=g.piece(slot);
        float start=76+124*slot, x=24+(target%8)*44+shape.w*22;
        float y=view.board+(target%64/8+shape.h)*44+28;
        Game expected=Game.restore(g.save());
        check(expected.place(slot,target%8,target%64/8)!=null,"expected move");
        int paused=pauses, resumed=resumes;
        long[] sweepStart={0};
        ui(()->{
            if (g.hyper) {
                sweepStart[0]=SystemClock.uptimeMillis();
                check(view.sweep.trigger(sweepStart[0],true,2,1,true),"start sweep before Home");
            }
            touch(MotionEvent.ACTION_DOWN,start,view.tray);
            touch(MotionEvent.ACTION_MOVE,x,y);
            activity.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        await(()->pauses>paused && !activity.hasWindowFocus(),"Home and pause");
        ui(()->{
            check(!view.beat.playing() && !view.cuesEnabled(),"audio continued on Home");
            // Query the original instant so a slow task switch cannot hide a missed cancel.
            if (g.hyper) check(view.sweep.elapsed(sweepStart[0])<0,"sweep survived Home");
        });
        getTargetContext().startActivity(new Intent(activity,GameActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        await(()->resumes>resumed && activity.hasWindowFocus(),"return to game");
        ui(()->{
            touch(MotionEvent.ACTION_UP,x,y);
            check(view.game.piece(slot)!=null,"stale release placed a piece");
            touch(MotionEvent.ACTION_DOWN,start,view.tray);
            touch(MotionEvent.ACTION_MOVE,x,y);
            touch(MotionEvent.ACTION_UP,x,y);
            check(view.game.save().equals(expected.save()),
                    "first drag after Home failed on "+view.page+", score "+view.game.score+" expected "+expected.score);
        });
    }

    private void waitForMusic() {
        await(()->view.beat.playing(),"Hyper playback");
        long[] head={0};
        ui(()->head[0]=view.beat.position());
        await(()->view.beat.position()!=head[0],"advancing playback head");
    }

    private void pauseHyper() {
        tapAt(357,view.header);
        await(()->view.page==GameView.Page.PAUSE && !view.isLayoutRequested(),"pause Hyper");
        ui(()->check(!view.beat.playing(),"pause did not stop music"));
    }

    private void resumeHyper() {
        tapAt(200,view.middle+53);
        await(()->view.page==GameView.Page.PLAY && !view.isLayoutRequested(),"resume Hyper");
    }

    private void audio() {
        waitForMusic();
        ui(()->{
            check(view.cuesEnabled(),"initial cues");
            view.beat.focusChanged(android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
            check(!view.beat.playing() && !view.cuesEnabled(),"interruption");
            view.beat.focusChanged(android.media.AudioManager.AUDIOFOCUS_GAIN);
            check(view.beat.playing() && view.cuesEnabled(),"focus gain");
        });
        pauseHyper();
        ui(()->{
            view.beat.focusChanged(android.media.AudioManager.AUDIOFOCUS_GAIN);
            check(!view.beat.playing(),"late gain resumed paused game");
        });
        tapAt(126,view.middle-114);
        await(()->!view.music && !view.isLayoutRequested(),"music off");
        resumeHyper();
        ui(()->check(!view.beat.playing() && view.cuesEnabled(),"effects only"));
        pauseHyper();
        tapAt(126,view.middle-114);
        await(()->view.music && !view.isLayoutRequested(),"music enabled");
        tapAt(200,view.middle-169);
        await(()->!view.game.sound && !view.isLayoutRequested(),"master mute");
        resumeHyper();
        ui(()->check(!view.beat.playing() && !view.cuesEnabled(),"muted master"));
        pauseHyper();
        tapAt(200,view.middle-169);
        await(()->view.game.sound && !view.isLayoutRequested(),"unmute");
        tapAt(274,view.middle-114);
        await(()->!view.cues && !view.isLayoutRequested(),"effects off");
        tapAt(200,view.middle-4);
        await(()->view.calm && !view.isLayoutRequested(),"Calm");
        resumeHyper();
        waitForMusic();
        ui(()->check(!view.cuesEnabled(),"music only"));
    }

    private void runTest() {
        SharedPreferences p=getTargetContext().getSharedPreferences("local",Context.MODE_PRIVATE);
        if (!restore) {
            check(p.edit().clear().putString("run",new Game(42).save())
                    .putString("hyper.run",new Game(7,true).save()).commit(),"fixture");
            launch();
            check(!view.beat.playing(),"Classic started music");
            // The very first touch must work, before any move forces a second layout.
            tapAt(357,view.header);
            await(()->view.page==GameView.Page.PAUSE && !view.isLayoutRequested(),"pause tap");
            tapAt(200,view.middle+28);
            await(()->view.page==GameView.Page.PLAY && !view.isLayoutRequested(),"resume tap");
            interruptDrag();
            String classic=view.game.save();
            await(()->!view.isLayoutRequested(),"layout after Classic move");
            tapAt(232,view.header);
            await(()->view.game.hyper && !view.isLayoutRequested(),"switch from Classic");
            waitForMusic();
            interruptDrag();
            audio();
            // The shell stops this process. Keep independent expected values for the next run.
            check(p.edit().putString("expectedClassic",classic).putString("expectedHyper",view.game.save())
                    .putInt("testPid",android.os.Process.myPid()).commit(),"save comparison");
        } else {
            check(p.getInt("testPid",-1)!=android.os.Process.myPid(),"expected a new process");
            launch();
            check(view.game.hyper && view.game.save().equals(p.getString("expectedHyper","")),"Hyper restore");
            waitForMusic();
            ui(()->check(view.calm && view.music && !view.cuesEnabled(),"mixer restore"));
            tapAt(232,view.header);
            await(()->!view.game.hyper,"tap Classic after process restart");
            check(view.game.save().equals(p.getString("expectedClassic","")),"Classic restore");
            ui(()->check(!view.beat.playing() && view.cuesEnabled(),"Classic audio after Hyper"));
            p.edit().remove("expectedClassic").remove("expectedHyper").remove("testPid").commit();
        }
        ui(activity::finish);
        await(()->activity.isDestroyed() && view.beat.released(),"audio release");
    }

    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            DeviceTest.requireEmulator();
            if ("sweep".equals(phase) || "reduced".equals(phase)) {
                new SweepTest(this).run("reduced".equals(phase));
                result.putString("stream","FOSSBlast SWEEP PASS "+phase);
            } else {
                runTest();
                result.putString("stream",restore ? "FOSSBlast PROCESS PASS" : "FOSSBlast HOME PASS");
            }
            finish(-1,result);
        } catch (Throwable t) {
            result.putString("stream","HOME FAIL\n"+Log.getStackTraceString(t));
            finish(0,result);
        }
    }
}
