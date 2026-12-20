package io.github.rebehzat.fossblast;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.WindowInsets;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Trigger through Activity input. Sample the Android renderer at fixed times
 * so even a software emulator can inspect the complete animation. */
final class SweepTest {
    private static final int TOP=150, MIDDLE=300, BOTTOM=450, END=600;
    private final Rect content=new Rect();
    private static final int[] FLAG={0xffe3393e,0xffe97820,0xffdaba1a,0xff13a85d,0xff2e71e5,0xff9644d9};
    private final HomeTest test;
    private final SharedPreferences prefs;
    private final File folder;

    SweepTest(HomeTest test) {
        this.test=test;
        Context target=test.getTargetContext();
        prefs=target.getSharedPreferences("local",Context.MODE_PRIVATE);
        folder=new File(target.getExternalFilesDir(null),"sweep-1.7");
        test.check(folder.isDirectory() || folder.mkdirs(),"frame directory");
    }

    private String fixture(boolean hyper) {
        Game game=new Game(37,hyper);
        test.check(game.piece(0)==Pieces.ALL[0],"need a single tile");
        for (int i=0;i<8;i++) if (i!=3) {
            game.cells[24+i]=1+i%7;
            game.cells[3+8*i]=7-i%7;
        }
        game.cells[9]=game.cells[10]=game.cells[17]=1;
        game.cells[45]=game.cells[46]=game.cells[53]=game.cells[54]=4;
        return game.save();
    }

    private void clear(boolean hyper,boolean calm,boolean expected) {
        test.ui(()->{
            GameView v=test.view;
            if (v.game.hyper!=hyper) v.getChildAt(0).performClick();
            test.check(v.game.hyper==hyper && v.game.lines==0,"mode and fixture");
            v.calm=calm;
            test.touch(MotionEvent.ACTION_DOWN,76,v.tray);
            test.touch(MotionEvent.ACTION_UP,76,v.tray);
            test.touch(MotionEvent.ACTION_DOWN,178,v.board+154);
            test.touch(MotionEvent.ACTION_UP,178,v.board+154);
            test.check(v.game.lines==2 && v.game.score==41,"cross clear");
            test.check((v.sweep.elapsed(v.movedAt)>=0)==expected,"trigger");
            if (expected) {
                long end=v.movedAt+END;
                test.check(!v.sweep.trigger(end-1,true,2,1,true),"overlapping clear");
                test.check(v.sweep.elapsed(end-1)==END-1,"sweep restarted or ended early");
                test.check(v.sweep.elapsed(end)<0,"sweep continued or queued");
            }
        });
    }

    private Bitmap frame(String name,int age) throws IOException {
        GameView v=test.view;
        Bitmap image=Bitmap.createBitmap(v.getWidth()/2,v.getHeight()/2,Bitmap.Config.ARGB_8888);
        test.ui(()->{
            Canvas c=new Canvas(image);
            c.scale(.5f,.5f);
            v.drawScene(c,v.movedAt+age);
        });
        if (name!=null) {
            try (FileOutputStream stream=new FileOutputStream(new File(folder,name+".png"))) {
                test.check(image.compress(Bitmap.CompressFormat.PNG,100,stream),"write "+name);
            }
        }
        return image;
    }

    private void suppressed(String name) throws IOException {
        Bitmap actual=frame(name,MIDDLE);
        test.ui(test.view.sweep::cancel);
        test.check(actual.sameAs(frame(null,MIDDLE)),name+" changed the frame");
    }

    // Use the window's actual bar margins, independently of the sweep.
    private void measureContent() {
        test.ui(()->{
            GameView v=test.view;
            WindowInsets in=v.getRootWindowInsets();
            content.set(Math.max(in.getStableInsetLeft(),in.getSystemWindowInsetLeft())/2,
                    Math.max(in.getStableInsetTop(),in.getSystemWindowInsetTop())/2,
                    (v.getWidth()-Math.max(in.getStableInsetRight(),in.getSystemWindowInsetRight()))/2,
                    (v.getHeight()-Math.max(in.getStableInsetBottom(),in.getSystemWindowInsetBottom()))/2);
            test.check(!content.isEmpty(),"missing app content");
        });
    }

    // Every sampled point across each interior must be the solid stripe
    // color, including where the header, score, tiles and tray are drawn.
    private void colors(Bitmap image,float top) {
        for (int band=0;band<6;band++) {
            int y0=content.top+Math.round((top+(band+.35f)*.05f)*content.height());
            int y1=content.top+Math.round((top+(band+.65f)*.05f)*content.height());
            for (int y=y0;y<y1;y++) for (int x=content.left+1;x<content.right-1;x+=3) {
                if (image.getPixel(x,y)!=FLAG[band])
                    throw new AssertionError("foreground stripe "+band+" at "+top+" near "+x+","+y);
            }
        }
    }

    private void outside(Bitmap actual,Bitmap reference) {
        for (int y=0;y<actual.getHeight();y+=2) for (int x=0;x<actual.getWidth();x+=2) {
            if (x<content.left-1 || x>content.right || y<content.top-1 || y>content.bottom)
                test.check(actual.getPixel(x,y)==reference.getPixel(x,y),"paint in system inset");
        }
    }

    private void compare(Bitmap actual,Bitmap reference) {
        int x=content.centerX(), leading=0, trailing=0;
        for (int y=content.top;y<content.bottom;y++) {
            float row=(y+.5f-content.top)/content.height();
            int a=actual.getPixel(x,y), b=reference.getPixel(x,y);
            if (row<.295f || row>.705f) test.check(a==b,"tint outside moving band");
            if (row>.31f && row<.34f && a!=b && a!=FLAG[0]) trailing++;
            if (row>.66f && row<.69f && a!=b && a!=FLAG[5]) leading++;
        }
        test.check(Math.min(leading,trailing)>content.height()*.02f,"missing soft edge");
    }

    private void placeDuringSweep() {
        test.ui(()->{
            GameView v=test.view;
            Game expected=Game.restore(v.game.save());
            int cell=24;
            while (cell<64 && !expected.fits(1,cell%8,cell/8)) cell++;
            test.check(cell<64 && expected.place(1,cell%8,cell/8)!=null,"second move fixture");
            float x=46+44*(cell%8), y=v.board+22+44*(cell/8);
            test.touch(MotionEvent.ACTION_DOWN,200,v.tray);
            test.touch(MotionEvent.ACTION_UP,200,v.tray);
            // Put the opaque body over the selected target before routing the tap.
            long next=SystemClock.uptimeMillis()-MIDDLE;
            test.check(v.sweep.trigger(next,true,1,3,true),"combo");
            float row=((v.top+y*v.unit)/2-content.top)/content.height();
            test.check(row>.35f && row<.65f,"target outside flag");
            test.touch(MotionEvent.ACTION_DOWN,x,y);
            test.touch(MotionEvent.ACTION_UP,x,y);
            test.check(v.game.save().equals(expected.save()),"sweep blocked placement");
            test.check(v.sweep.elapsed(v.movedAt)>=0,"placement outside sweep");
            test.check(v.sweep.elapsed(next+MIDDLE)==MIDDLE,"placement replaced sweep");
            v.suspend();
            test.check(v.sweep.elapsed(next+MIDDLE)<0,"pause cancellation");
        });
    }

    void run(boolean reduced) throws IOException {
        test.check(prefs.edit().clear().putBoolean("activeHyper",reduced)
                .putBoolean("music",false).putBoolean("sound",false).putBoolean("haptics",false)
                .putString("run",fixture(false)).putString("hyper.run",fixture(true)).commit(),"seed");
        test.launch();
        measureContent();
        test.check(ValueAnimator.areAnimatorsEnabled()!=reduced,"Android animation setting");
        if (reduced) {
            clear(true,false,false);
            suppressed("reduced");
        } else {
            clear(false,false,false);
            suppressed("classic");
            clear(true,true,false);
            suppressed("calm");
            test.ui(()->test.view.getChildAt(0).performClick());
            test.check(prefs.edit().putString("hyper.run",fixture(true)).commit(),"reset fixture");
            clear(true,false,true);
            frame("enter",75);
            // Include the child view's pressed highlight in the compositing test.
            test.ui(()->test.view.getChildAt(2).setPressed(true));
            Bitmap top=frame("top",TOP);
            test.ui(()->test.view.getChildAt(2).setPressed(false));
            colors(top,0);
            Bitmap middle=frame("middle",MIDDLE);
            colors(middle,.35f);
            Bitmap bottom=frame("bottom",BOTTOM);
            colors(bottom,.70f);
            frame("exit",525);
            Bitmap end=frame("end",END);
            test.ui(()->{
                GameView v=test.view;
                test.check(v.sweep.trigger(v.movedAt+END,true,1,3,true),"next clear at 600 ms");
                test.check(v.sweep.elapsed(v.movedAt+END)==0,"late start");
                v.sweep.cancel();
            });
            outside(top,frame(null,TOP));
            outside(bottom,frame(null,BOTTOM));
            compare(middle,frame("reference",MIDDLE));
            test.check(end.sameAs(frame(null,END)),"sweep did not exit");
            placeDuringSweep();
        }
        test.ui(test.activity::finish);
    }
}
