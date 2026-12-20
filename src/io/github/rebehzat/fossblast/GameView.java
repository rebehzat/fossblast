package io.github.rebehzat.fossblast;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import android.view.accessibility.AccessibilityNodeInfo;
import static io.github.rebehzat.fossblast.Studio.*;

/** Draws one scene with semantic Android controls on top of the canvas. */
final class GameView extends FrameLayout {
    enum Page { PLAY, PAUSE, HELP, CONFIRM, OVER }
    private final GameActivity host;
    private final Studio art = new Studio();
    private final Chimes chimes;
    final Beat beat;
    boolean music,cues;
    Game game;
    Page page;
    private Page beforeHelp;
    private Bitmap background;
    private final Rect bars = new Rect();
    private final Rect sweepInsets = new Rect();
    private boolean haveInsets;
    private long frameTime;
    float unit, left, top, header, scores, board, tray, hint, middle;
    private final int slop;
    private int pointer = -1, held = -1, choice = -1;
    private float downX, downY, fx, fy;
    private boolean dragging;
    private long gestureStart;
    private boolean childGesture;
    boolean foreground, calm;
    private int targetX, targetY;
    private boolean valid, snapped;
    private int previewMask, rejected=-1;
    private long rejectedAt, pickedAt, snappedAt;
    private float beatPhase;
    // At most one ambient redraw pending, even while touch events request frames.
    private boolean queued;
    private final Runnable ambient=()->{ queued=false; invalidate(); };
    private final boolean[] playable = new boolean[3];
    private final Pieces.Shape[] hand = new Pieces.Shape[3];
    private String message,playHint;
    private long clearTargets;
    private float rainbowPhase;
    private long messageUntil;
    final PrideSweep sweep=new PrideSweep();
    long movedAt;
    private Game.Move last;
    private Pieces.Shape placed;
    private int placedX, placedY;
    private boolean fresh, ended;
    private String scoreText, bestText, linesText, reward;
    private final Runnable finishRun = () -> {
        if (game.over() && page == Page.PLAY) {
            setPage(Page.OVER);
            playEnd();
        }
    };

    GameView(GameActivity host, Game game, Chimes chimes) {
        super(host);
        this.host=host;
        this.game=game;
        calm=host.calm();
        this.chimes=chimes;
        music=host.music();
        cues=host.cues();
        beat=new Beat(host,chimes);
        slop = ViewConfiguration.get(host).getScaledTouchSlop();
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        page = game.over() ? Page.OVER : game.paused ? Page.PAUSE : Page.PLAY;
        syncHand();
    }

    void syncAudio() {
        beat.enable(foreground && hasWindowFocus() && game.hyper && music && game.sound
                && page==Page.PLAY && !ended);
    }

    boolean cuesEnabled() {
        return game.sound && foreground && hasWindowFocus() && (!game.hyper || cues)
                && !beat.interrupted();
    }

    private void playEnd() { if (cuesEnabled()) chimes.play(Chimes.REST,0); }

    private void syncHand() {
        for (int i=0;i<3;i++) {
            hand[i]=game.piece(i);
            playable[i]=game.playable(i);
        }
        ended=!playable[0] && !playable[1] && !playable[2];
        scoreText=Long.toString(game.score);
        bestText=Long.toString(game.best);
        linesText=Long.toString(game.lines);
        if (game.hyper) {
            playHint=game.combo>0 ? "×"+game.combo+" combo   ·   "+(game.grace ? "Grace move used" : "One grace move")
                    : "Fill a row or column   ·   Tap a piece for hints";
        } else {
            playHint=game.combo>0 ? "×"+game.combo+" combo   ·   Next line bonus ×"+(game.combo+1) :
                    game.score==0 ? "Drag a piece, or tap one to see where it fits" :
                    "Fill a row or column to clear it";
        }
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        Rect b = new Rect(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
        if (Build.VERSION.SDK_INT>=28 && insets.getDisplayCutout()!=null) {
            DisplayCutout dc = insets.getDisplayCutout();
            b.top=Math.max(b.top,dc.getSafeInsetTop());
            b.bottom=Math.max(b.bottom,dc.getSafeInsetBottom());
            b.left=Math.max(b.left,dc.getSafeInsetLeft());
            b.right=Math.max(b.right,dc.getSafeInsetRight());
        }
        // Reserve even transient bars for the sweep without shifting the
        // existing board layout or changing touch coordinates.
        if (Build.VERSION.SDK_INT>=30) {
            Insets safe=insets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            sweepInsets.set(Math.max(b.left,safe.left),Math.max(b.top,safe.top),
                    Math.max(b.right,safe.right),Math.max(b.bottom,safe.bottom));
        } else {
            sweepInsets.set(Math.max(b.left,insets.getStableInsetLeft()),
                    Math.max(b.top,insets.getStableInsetTop()),
                    Math.max(b.right,insets.getStableInsetRight()),
                    Math.max(b.bottom,insets.getStableInsetBottom()));
        }
        haveInsets=true;
        if (!b.equals(bars)) { bars.set(b); layoutScene(); }
        return insets;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        layoutScene();
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        // onSizeChanged can recreate the actions *after* FrameLayout has measured
        // its children. Give new controls their real hit boxes on this same pass.
        for (int i=0;i<getChildCount();i++) {
            View v=getChildAt(i);
            LayoutParams params=(LayoutParams)v.getLayoutParams();
            if (v.getMeasuredWidth()!=params.width || v.getMeasuredHeight()!=params.height) {
                v.measure(MeasureSpec.makeMeasureSpec(params.width,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(params.height,MeasureSpec.EXACTLY));
            }
        }
        super.onLayout(changed,l,t,r,b);
    }

    private void layoutScene() {
        int w=getWidth()-bars.left-bars.right, h=getHeight()-bars.top-bars.bottom;
        if (w<=0 || h<=0) return;
        // Insets can settle after the first DOWN on return. Do not lose that stream.
        unit=Math.min(Math.min(w/400f,h/704f),getResources().getDisplayMetrics().density*1.65f);
        float height=Math.min(945,h/unit);
        float extra=height-704;
        top=bars.top+(h-height*unit)/2;
        left=bars.left+(w-400*unit)/2;
        middle=height/2;
        header=36+extra*.09f;
        scores=111+extra*.23f;
        board=160+extra*.39f;
        tray=603+extra*.72f;
        hint=685+extra*.82f;
        background=art.scenery(getWidth(), getHeight(),left,top,unit,board,tray,game.hyper,header,scores);
        controls();
    }

    private float slotCenter(int i) { return 76 + 124*i; }

    private void resetTouch() {
        pointer=-1;
        held=-1;
        dragging=false;
        valid=false;
        snapped=false;
        invalidate();
    }

    private void cancelGesture() {
        resetTouch();
        if (childGesture) {
            childGesture=false;
            MotionEvent cancel=MotionEvent.obtain(gestureStart,SystemClock.uptimeMillis(),
                    MotionEvent.ACTION_CANCEL,0,0,0);
            try { super.dispatchTouchEvent(cancel); } finally { cancel.recycle(); }
        }
    }

    private void interruptInput() {
        rejected=-1;
        cancelGesture();
        cancelPendingInputEvents();
        if (choice>=0) { choice=-1; controls(); }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) {
            sweep.cancel();
            interruptInput();
            beat.enable(false);
            chimes.hush();
        } else {
            syncAudio();
            if (game.hyper) invalidate();
        }
    }

    void backgrounded() {
        sweep.cancel();
        foreground=false;
        beat.enable(false);
        interruptInput();
        if (ended) setPage(Page.OVER);
        else host.persist(game);
    }

    private void setPage(Page next) {
        sweep.cancel();
        if (ended) next=Page.OVER;
        cancelGesture();
        removeCallbacks(finishRun);
        choice=-1;
        message=null;
        last=null;
        rejected=-1;
        page=next;
        game.paused=next!=Page.PLAY && next!=Page.OVER;
        if (game.paused) chimes.hush();
        syncAudio();
        host.persist(game);
        controls();
    }

    void suspend() {
        setPage(game.over() ? Page.OVER : Page.PAUSE);
    }

    void shutdown() {
        sweep.cancel();
        cancelGesture();
        removeCallbacks(finishRun);
        removeCallbacks(ambient);
        beat.close();
    }

    boolean back() {
        if (page==Page.CONFIRM) setPage(Page.PAUSE);
        else if (page==Page.HELP) setPage(beforeHelp);
        else if (page==Page.PLAY) {
            if (choice>=0 || pointer>=0 || childGesture) interruptInput();
            else suspend();
        } else return false;
        return true;
    }

    private void switchMode() {
        chimes.hush();
        host.persist(game);
        game=host.load(!game.hyper);
        syncHand();
        setPage(Page.PLAY);
        layoutScene();
        if (!ended) tell(game.hyper ? "Hyper   ·   Fill rows or columns" : "Classic   ·   Fill rows or columns");
    }

    private String switchLabel() { return game.hyper ? "Play Classic" : "Play Hyper"; }

    private boolean effects() { return !calm && ValueAnimator.areAnimatorsEnabled(); }

    private void startOver() {
        game=game.restart(host.newSeed());
        syncHand();
        setPage(Page.PLAY);
    }

    private void help() { beforeHelp=page; setPage(Page.HELP); }

    // All buttons also support keyboard focus, switch access and accessibility ACTION_CLICK.
    private final class Action extends View {
        final Runnable task;
        Action(String desc, Runnable task) {
            super(host);
            this.task=task;
            setContentDescription(desc);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setClickable(task!=null);
            setFocusable(task!=null);
            setSoundEffectsEnabled(false);
            setWillNotDraw(false);
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            n.setClassName(task==null ? "android.widget.TextView" : "android.widget.Button");
        }
        @Override public boolean performClick() {
            if (!foreground || task==null || getParent()==null) return false;
            super.performClick();
            task.run();
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            if (isPressed() || isFocused()) {
                art.on(c);
                float r=10*unit;
                if (isPressed()) art.box(0,0,getWidth(),getHeight(),r,0x24ffffff);
                if (isFocused()) art.outline(unit,unit,getWidth()-unit,getHeight()-unit,r,2*unit,ICE);
            }
        }
    }

    private void add(String desc,float x,float y,float w,float h,Runnable task) {
        LayoutParams lp=new LayoutParams(Math.round(w*unit),Math.round(h*unit), Gravity.TOP|Gravity.LEFT);
        lp.leftMargin=Math.round(left+(x-w/2)*unit);
        lp.topMargin=Math.round(top+(y-h/2)*unit);
        addView(new Action(desc,task),lp);
    }

    private void controls() {
        if (unit==0) return;
        removeAllViews();
        if (page==Page.PLAY) {
            if (ended) { invalidate(); return; }
            add(switchLabel(),232,header,85,52,this::switchMode);
            add("How to play",302,header,52,54,this::help);
            add("Pause and settings",357,header,52,54,this::suspend);
            add("Score "+scoreText+". Best "+bestText+". Lines "+game.lines+". Combo "+game.combo,
                200,scores,366,72,null);
            for (int i=0;i<3;i++) {
                final int slot=i;
                Pieces.Shape s=hand[i];
                if (s==null) continue;
                String name=NAMES[game.color(i)]+" "+s.name+", "+s.w+" wide by "+s.h+" tall";
                add(name+(playable[i] ? (choice==i ? ", selected" : "") : ", no space yet"),
                    slotCenter(i),tray,122,128,()->select(slot,false));
            }
            clearTargets=0;
            if (choice>=0) {
                for (int j=0;j<64;j++) {
                    final int x=j%8, y=j/8;
                    if (game.fits(choice,x,y)) {
                        int n=game.previewClears(choice,x,y).count();
                        if (n>0) clearTargets|=1L<<j;
                        add("Place with top left at row "+(y+1)+", column "+(x+1)+
                            (n>0 ? ". Clears "+n+(n==1?" line":" lines") : ""),
                            46+x*44, board+22+y*44,44,44,()->commit(choice,x,y));
                    }
                }
            } else {
                StringBuilder map=new StringBuilder("Board. Occupied columns by row.");
                for (int y=0;y<8;y++) {
                    map.append(" Row ").append(y+1).append(", ");
                    boolean empty=true;
                    for (int x=0;x<8;x++) if (game.cells[y*8+x]!=0) {
                        map.append(x+1).append(", ");
                        empty=false;
                    }
                    if (empty) map.append("empty. ");
                }
                add(map.toString(),200,board+176,352,352,null);
            }
        } else {
            dialog(null);
        }
        invalidate();
    }

    private void tell(String text) {
        message=text;
        messageUntil=SystemClock.uptimeMillis()+1800;
        announceForAccessibility(text);
        postInvalidateDelayed(1810);
        invalidate();
    }

    private void feedback(int kind) {
        if (game.haptics && foreground && hasWindowFocus()) performHapticFeedback(kind);
    }

    private void pick() {
        pickedAt=SystemClock.uptimeMillis();
        feedback(HapticFeedbackConstants.VIRTUAL_KEY);
        invalidate();
    }

    private void reject(int slot,String hint) {
        if (game.hyper) {
            rejected=slot;
            rejectedAt=SystemClock.uptimeMillis();
            feedback(Build.VERSION.SDK_INT>=30 ? HapticFeedbackConstants.REJECT
                    : HapticFeedbackConstants.KEYBOARD_TAP);
        }
        if (game.hyper) postInvalidateDelayed(470);
        tell(hint);
    }

    private void select(int slot,boolean fromTouch) {
        if (slot<0 || slot>2 || hand[slot]==null) return;
        if (!playable[slot]) { reject(slot,"No space for this piece yet"); return; }
        if (game.hyper && !fromTouch && choice!=slot) pick();
        message=null;
        choice=choice==slot ? -1 : slot;
        controls();
        if (choice>=0) announceForAccessibility(game.hyper && clearTargets!=0
                ? "Choose a position for the top left. Gold stars clear lines."
                : "Choose a dot for the top left of the piece.");
    }

    private void commit(int slot,int x,int y) {
        if (page!=Page.PLAY) return;
        long before=game.dealt();
        Pieces.Shape piece=game.piece(slot);
        Game.Move result=game.place(slot,x,y);
        if (result==null) { reject(slot,"Choose a highlighted dot"); return; }
        choice=-1;
        message=null;
        last=result;
        placed=piece;
        placedX=x; placedY=y;
        fresh=before!=game.dealt();
        movedAt=SystemClock.uptimeMillis();
        int n=last.clears.count();
        sweep.trigger(movedAt,game.hyper,n,game.combo,effects() && inPlay());
        reward=(n>1 ? n+" LINES   " : n==1 ? "LINE   " : "")+"+"+last.points+
            (game.combo>1 ? "   ×"+game.combo+" COMBO" : "");
        syncHand();
        host.persist(game);
        controls();
        announceForAccessibility(reward+". Score "+scoreText);
        if (game.hyper) {
            // One action per release, including a combined clear and placement.
            if (n==0) feedback(HapticFeedbackConstants.CONTEXT_CLICK);
            else if (n>1 || game.combo>1) feedback(HapticFeedbackConstants.LONG_PRESS);
            else feedback(Build.VERSION.SDK_INT>=30 ? HapticFeedbackConstants.CONFIRM
                    : HapticFeedbackConstants.VIRTUAL_KEY);
        } else if (game.haptics) performHapticFeedback(n>0 && Build.VERSION.SDK_INT>=30
            ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.KEYBOARD_TAP);
        if (cuesEnabled()) {
            if (game.hyper) chimes.hyper(n,game.combo);
            else chimes.play(n==0 ? Chimes.PLUCK : (n>1 || game.combo>1) ? Chimes.BLOOM : Chimes.SWEEP,game.combo);
        }
        if (!effects() && n>0) {
            message=reward;
            messageUntil=movedAt+1350;
            postInvalidateDelayed(1360);
        }
        if (ended) {
            syncAudio();
            postDelayed(finishRun,effects() ? 760 : 0);
        }
    }

    private boolean passDownToControls(MotionEvent e) {
        childGesture=super.dispatchTouchEvent(e);
        return childGesture;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action=e.getActionMasked();
        if (!foreground) return false;
        if (action==MotionEvent.ACTION_DOWN) {
            cancelGesture();
            rejected=-1;
            gestureStart=e.getDownTime();
            if (page!=Page.PLAY || ended || unit<=0) return passDownToControls(e);
            float x=(e.getX()-left)/unit, y=(e.getY()-top)/unit;
            int slot=(int)Math.floor((x-14)/124);
            if (slot>=0 && slot<3 && Math.abs(y-tray)<68 && hand[slot]!=null) held=slot;
            else if (x<24 || x>=376 || y<board || y>=board+352) return passDownToControls(e);
            if (game.hyper && held>=0 && playable[held] && choice!=held) pick();
            pointer=e.getPointerId(0);
            downX=e.getX(); downY=e.getY();
            fx=x; fy=y;
            return true;
        }
        // Never forward the tail of an abandoned drag to a newly visible button.
        if (pointer<0 && !childGesture) return false;
        // Parents can synthesize CANCEL with a fresh timestamp. Android 9's input
        // command also restamps MOVE/UP. Reject older streams, then check pointer ID.
        if (action==MotionEvent.ACTION_CANCEL) {
            if (e.getDownTime()==0 || e.getDownTime()>=gestureStart) cancelGesture();
            return true;
        }
        if (e.getDownTime()<gestureStart) return true;
        if ((e.getFlags() & MotionEvent.FLAG_CANCELED)!=0 || action==MotionEvent.ACTION_POINTER_DOWN ||
                action==MotionEvent.ACTION_POINTER_UP || e.getPointerCount()!=1) {
            cancelGesture();
            return true;
        }
        if (childGesture) {
            if (action==MotionEvent.ACTION_UP) childGesture=false;
            return super.dispatchTouchEvent(e);
        }
        int i=e.findPointerIndex(pointer);
        if (i<0) { resetTouch(); return true; }
        fx=(e.getX(i)-left)/unit; fy=(e.getY(i)-top)/unit;
        if (Math.hypot(e.getX(i)-downX,e.getY(i)-downY)>slop) dragging=true;
        if (held>=0 && dragging) {
            aim();
            if (game.hyper && valid && !snapped && action==MotionEvent.ACTION_MOVE) {
                snapped=true;
                snappedAt=SystemClock.uptimeMillis();
                // One detent per drag. Skip it on fast flicks close to the pickup.
                if (snappedAt-pickedAt>=65) feedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        }
        if (action==MotionEvent.ACTION_UP) {
            int slot=held;
            boolean drop=dragging && valid;
            boolean tap=!dragging;
            resetTouch();
            if (drop) commit(slot,targetX,targetY);
            else if (tap && slot>=0) select(slot,true);
            else if (tap && choice>=0 && fx>=24 && fx<376 && fy>=board && fy<board+352)
                commit(choice,(int)((fx-24)/44),(int)((fy-board)/44));
            else if (tap && choice<0) tell("Choose a piece below");
            else if (slot>=0 && !playable[slot]) reject(slot,"No space for this piece yet");
            else if (slot>=0 && fy>board && fy<board+373 && fx>=24 && fx<=376)
                reject(slot,"Move until the edges light up");
        }
        invalidate();
        return true;
    }

    private float lift(Pieces.Shape s) { return 28 + s.h*22; }

    private void aim() {
        Pieces.Shape s=hand[held];
        float x=(fx-24)/44-s.w*.5f;
        float y=(fy-lift(s)-board)/44-s.h*.5f;
        int oldX=targetX, oldY=targetY;
        boolean wasValid=valid;
        targetX=Math.max(0, Math.min(8-s.w, Math.round(x)));
        targetY=Math.max(0, Math.min(8-s.h, Math.round(y)));
        valid=fx>=7 && fx<=393 && fy>=board && fy<=board+408 &&
            y>=-s.h*.5f-.5f && y<=8-s.h+.66f && game.fits(held,targetX,targetY);
        if (valid && (!wasValid || oldX!=targetX || oldY!=targetY))
            previewMask=game.preview(held,targetX,targetY);
    }

    private boolean inPlay() {
        return foreground && page==Page.PLAY && hasWindowFocus() && isShown();
    }

    @Override public void draw(Canvas c) {
        drawScene(c,SystemClock.uptimeMillis());
    }

    void drawScene(Canvas c,long now) {
        frameTime=now;
        super.draw(c);
        // Composite last, after the board, drag preview and all child controls.
        // This is paint on the app canvas, with no view or input listener.
        int age=sweep.elapsed(now);
        if (age>=0 && haveInsets) art.wash(c,getWidth(),getHeight(),sweepInsets,age);
    }

    @Override protected void onDraw(Canvas c) {
        if (background==null) return;
        long now=frameTime;
        boolean motion=effects();
        boolean animate=game.hyper && motion && inPlay();
        if (!animate) sweep.cancel();
        int sweepAge=sweep.elapsed(now);
        c.drawBitmap(background,0,0,null);
        art.on(c);
        c.save();
        c.translate(left,top);
        c.scale(unit,unit);
        long age=last==null ? 2000 : now-movedAt;
        if (!motion) age=2000;
        if (game.hyper) {
            if (animate) {
                rainbowPhase=(now%14000L)/14000f;
                beatPhase=beat.phase(now);
            }
            art.aurora(board,tray,motion ? rainbowPhase : 0,motion ? beatPhase : .5f);
            if (animate && sweepAge<0 && !queued && (last==null || age>=790 || (age>=480 && last.clears.count()==0))) {
                queued=true;
                postDelayed(ambient,32);
            }
        }
        art.caps("BEST",82,scores-14,GOLD);
        art.label(bestText,67,scores+12,23,WHITE,STRONG,97);
        for (int i=-1;i<=1;i++) art.line(302,scores-14+i*5,316,scores-14+i*5,2.4f,
                game.hyper ? spectrum(2+i*2) : ICE);
        art.caps("LINES",350,scores-14,ICE);
        art.label(linesText,333,scores+12,23,WHITE,STRONG,97);
        art.caps("SCORE",200,scores-25,SOFT);
        float bump=age<210 ? (float)Math.sin(age*Math.PI/210)*4 : 0;
        art.label(scoreText,200,scores+9,47+bump,WHITE,STRONG,148);
        for (int i=0;i<64;i++) {
            float x=24+(i%8)*44,y=board+(i/8)*44;
            if (game.cells[i]>0) {
                float d=44;
                if (age<210 && x>=24+placedX*44 && y>=board+placedY*44) {
                    for (int j=0;j<placed.x.length;j++)
                        if (i%8==placedX+placed.x[j] && i/8==placedY+placed.y[j]) {
                            d+=3.4f*(float)Math.sin(age*Math.PI/210);
                            break;
                        }
                }
                art.tile(x+22-d/2,y+22-d/2,d,game.cells[i],1);
            }
            if (choice>=0 && !dragging && game.fits(choice,i%8,i/8)) {
                if (game.hyper && (clearTargets & (1L<<i))!=0) {
                    art.dot(x+22,y+22,11,0xff101638);
                    art.star(x+22,y+22,10,GOLD);
                } else {
                    art.dot(x+22,y+22,6,0xff121938);
                    art.dot(x+22,y+22,4,ICE);
                }
            }
        }
        if (age<220 && last.clears.count()==0) {
            float t=age/220f;
            for (int i=0;i<placed.x.length;i++) {
                float x=24+(placedX+placed.x[i])*44, y=board+(placedY+placed.y[i])*44;
                art.box(x+1,y+1,x+43,y+42,7,alpha(0x75ffffff,1-t));
            }
        }
        for (int i=0;i<3;i++) {
            Pieces.Shape s=hand[i];
            float cx=slotCenter(i);
            if (s==null) {
                art.star(cx,tray,6,0x538392c9);
                continue;
            }
            if (game.hyper && (held==i || choice==i) && !dragging) {
                float t=motion ? Math.min(1,(now-pickedAt)/210f) : 1;
                art.outline(cx-56,tray-58,cx+56,tray+58,16,2+2*(1-t),ICE);
            }
            if (game.hyper && rejected==i && now-rejectedAt<460) {
                float strength=motion ? 1-(now-rejectedAt)/460f : 1;
                art.outline(cx-56,tray-58,cx+56,tray+58,16,2.4f,alpha(0xffff91ad,strength));
            }
            if (choice==i && !dragging) {
                art.box(cx-57,tray-59,cx+57,tray+59,18,0x263ff1dd);
                art.outline(cx-57,tray-59,cx+57,tray+59,18,1.8f,ICE);
            }
            float size=Math.min(28,108f/Math.max(s.w,s.h));
            if (game.hyper && motion && !dragging && (held==i || choice==i) && now-pickedAt<210)
                size*=1+.055f*(float)Math.sin((now-pickedAt)*Math.PI/210);
            if (fresh && age<300) {
                float t=Math.max(0, Math.min(1,(age-i*32)/225f));
                size*=1-(float)Math.pow(1-t,3)*.65f;
            }
            float opacity=dragging && held==i ? .21f : playable[i] ? 1 : .38f;
            art.shape(s,cx-s.w*size/2,tray-s.h*size/2,size,game.color(i),opacity);
        }
        String advice=message!=null && now<messageUntil ? message :
                choice>=0 && game.hyper && clearTargets!=0 ? "Tap to place   ·   Gold stars clear lines" :
                choice>=0 ? "Tap a dot for the piece’s top left" :
                playHint;
        art.label(advice,200,hint,14,choice>=0 || game.combo>0 ? ICE : SOFT,MED,362);
        boolean celebrating=age<(last!=null && last.clears.count()==0 ? 480 : 790);
        if (celebrating) celebration(c,age);
        if (celebrating || sweepAge>=0) postInvalidateOnAnimation();
        if (dragging && held>=0) drawDrag(now,motion);
        if (page!=Page.PLAY) {
            c.drawColor(0xc1050820);
            dialog(c);
        }
        c.restore();
    }

    private void drawDrag(long now,boolean motion) {
        Pieces.Shape s=hand[held];
        int color=game.color(held);
        if (!valid) {
            art.shape(s,fx-s.w*22,fy-lift(s)-s.h*22,44,color,.77f);
            return;
        }
        for (int i=0;i<64;i++) if (Game.cleared(previewMask,i)) {
            float x=24+i%8*44, y=board+i/8*44;
            art.box(x+1,y+1,x+43,y+43,7,0x55ffffff);
            art.outline(x+1,y+1,x+43,y+43,7,2,game.hyper ? spectrum(i) : WHITE);
        }
        float x=24+targetX*44,y=board+targetY*44;
        for (int i=0;i<s.x.length;i++) {
            float xx=x+s.x[i]*44, yy=y+s.y[i]*44;
            art.box(xx,yy,xx+44,yy+44,8,alpha(TINT[color],.7f));
            art.outline(xx,yy,xx+44,yy+44,8,2,WHITE);
        }
        art.shape(s,x,y-4,44,color,.94f);
        if (game.hyper && motion) {
            art.wake(x+s.w*22,y+s.h*44,fx,fy-10);
            if (snapped && now-snappedAt<230)
                art.snap(x,y,s.w*44,s.h*44,(now-snappedAt)/230f);
        }
    }

    private void hyperLanding(Canvas c,long age,int n) {
        float cx=24+(placedX+placed.w*.5f)*44, cy=board+(placedY+placed.h*.5f)*44;
        c.save();
        c.clipRect(12,board-11,388,board+363);
        if (n==0) {
            float t=Math.min(1,age/450f);
            for (int i=0;i<14;i++) {
                double angle=i*Math.PI/7+t*.64;
                float r=14+(1-(1-t)*(1-t))*43;
                float x=cx+(float)Math.cos(angle)*r, y=cy+(float)Math.sin(angle)*r;
                art.star(x,y,(i%3+4)*(1-t),alpha(spectrum(i),1-t*t));
            }
        } else {
            // Let the tiles shrink away under a single colored bloom.
            if (age<210) {
                float t=age/210f, d=44*(1-t*t);
                for (int i=0;i<64;i++) if (last.clears.contains(i))
                    art.tile(46+(i%8)*44-d/2,board+22+(i/8)*44-d/2,d,last.beforeClear[i],1-t);
            }
            if (age<610) {
                float t=age/610f;
                for (int i=0;i<8;i++) {
                    if ((last.mask & (1<<i))!=0) art.bloom(200,board+22+i*44,false,t);
                    if ((last.mask & (256<<i))!=0) art.bloom(46+i*44,board+176,true,t);
                }
                art.ripple(cx,cy,t,n>1 || game.combo>1);
            }
            int perCell=Math.min(6,64/(n*8));
            int k=0;
            for (int i=0;i<64;i++) if (last.clears.contains(i)) {
                for (int j=0;j<perCell;j++,k++)
                    art.confetti(46+i%8*44,board+22+i/8*44,k,age/790f);
            }
        }
        c.restore();
    }

    private void celebration(Canvas c,long age) {
        int n=last.clears.count();
        if (game.hyper) hyperLanding(c,age,n);
        else if (n>0 && age<630) {
            for (int i=0;i<64;i++) if (last.clears.contains(i)) {
                int tint=last.beforeClear[i];
                float cx=46+i%8*44, cy=board+22+i/8*44;
                float t=Math.max(0,(age-11*((i%8)+(i/8)))/460f);
                if (t>=1) continue;
                if (t<.53f) {
                    float d=44*(1+Math.min(.1f,t*.7f)-Math.max(0,t-.16f)*2.95f);
                    art.tile(cx-d/2,cy-d/2,d,tint,1);
                    int sparkle=0xecffffff;
                    art.box(cx-d/2,cy-d/2,cx+d/2,cy+d/2,d*.17f,alpha(sparkle,1-t));
                }
                int fragments=4;
                for (int k=0;k<fragments;k++) {
                    double a=i*19.73+k*Math.PI*2/fragments;
                    float dist=(35+((i*7+k*9)%35))*t;
                    float x=cx+(float)Math.cos(a)*dist, y=cy+(float)Math.sin(a)*dist+58*t*t-42*t;
                    float size=(k+3)*(1-t);
                    if (k==0) art.star(x,y,size*3,alpha(WHITE,1-t*t));
                    else {
                        c.save();
                        c.rotate(i*9+t*225,x,y);
                        art.box(x-size,y-size,x+size,y+size,1.8f,alpha(TINT[tint],1-t*t));
                        c.restore();
                    }
                }
            }
        }
        float t=Math.min(1,age/(n==0 ? 475f : 785f));
        float a=Math.min(1,(1-t)*3);
        float x=n==0 ? Math.max(50, Math.min(350,24+(placedX+placed.w*.5f)*44)) : 200;
        float y=n==0 ? board+placedY*44-4-29*t : board+177-43*t;
        if (n==0) {
            art.label(reward,x,y+1.5f,21,alpha(0xff08112c,a),STRONG,80);
            art.label(reward,x,y,21,alpha(WHITE,a),STRONG,80);
        } else {
            float w=game.combo>1 ? 139 : 78;
            art.box(x-w,y-22,x+w,y+22,22,alpha(0xf2111637,a));
            art.outline(x-w,y-22,x+w,y+22,22,1.4f,alpha(ICE,a));
            art.label(reward,x,y,19,alpha(WHITE,a),STRONG,w*2-24);
        }
    }

    private void button(Canvas c,String label,float dy,boolean primary,Runnable task) {
        float y=middle+dy;
        if (c==null) {
            add(label,200,y,288,54,task);
            return;
        }
        art.box(56,y-25,344,y+27,15,primary ? 0xff187c91 : 0xff0f143a);
        art.box(56,y-26,344,y+23,15,primary ? ICE : 0xff313c70);
        art.label(label,200,y-1,18,primary ? 0xff0e2445 : WHITE,BOLD,256);
    }

    private void toggle(Canvas c,String label,float dy,boolean value,Runnable task) {
        float y=middle+dy;
        if (c==null) {
            add(label+(value ? " on" : " off"),200,y,288,55,task);
            return;
        }
        art.box(56,y-25,344,y+25,14,0xff252e59);
        art.label(label,128,y,17,WHITE,BOLD,128);
        art.label(value ? "On" : "Off",244,y,15,value ? ICE : SOFT,MED,48);
        art.box(275,y-13,324,y+13,13,value ? ICE : 0xff657093);
        art.dot(value ? 311 : 288,y,10,value ? 0xff142047 : WHITE);
    }

    private void mixer(Canvas c,float x,String name,boolean value,boolean isMusic) {
        float y=middle-114;
        if (c==null) {
            add(name+(value ? " on" : " off")+(game.sound ? "" : ", muted by Sound"),x,y,140,54,()->{
                if (isMusic) music=!music;
                else cues=!cues;
                host.persist(game);
                controls();
            });
            return;
        }
        art.box(x-70,y-25,x+70,y+25,14,0xff252e59);
        art.label(name,x-28,y,15,WHITE,BOLD,66);
        art.label(value ? "On" : "Off",x+27,y,14,value && game.sound ? ICE : SOFT,MED,38);
        art.dot(x+52,y,5,value && game.sound ? ICE : 0xff6879aa);
    }

    // One source of bounds and labels for the visible dialog and its accessibility tree.
    private void dialog(Canvas c) {
        int half=page==Page.HELP ? 291 : page==Page.PAUSE ? 298 : page==Page.OVER ? 212 : 184;
        String title=page==Page.PAUSE ? "Paused" : page==Page.OVER ? "Run complete" :
                     page==Page.HELP ? "How to play" : "Start over?";
        float y=middle-half;
        if (c!=null) {
            art.box(30,y+5,370,middle+half+6,30,0xff080c28);
            art.box(30,y,370,middle+half,30,0xff191f46);
            art.outline(30,y,370,middle+half,30,1.4f,0xff59639f);
            art.label(title,200,y+46,30,WHITE,STRONG,300);
        } else add(title,200,y+46,300,48,null);
        if (page==Page.PAUSE) {
            if (c!=null) art.caps(game.hyper ? "HYPER ENDLESS" : "CLASSIC ENDLESS",200,y+81,ICE);
            boolean hyper=game.hyper;
            toggle(c,"Sound",hyper ? -169 : -160,game.sound,()->{
                game.sound=!game.sound;
                if (!game.sound) chimes.hush();
                else if (!game.hyper) chimes.play(Chimes.PLUCK,0);
                host.persist(game);
                controls();
            });
            if (hyper) {
                mixer(c,126,"Music",music,true);
                mixer(c,274,"SFX",cues,false);
            }
            toggle(c,"Haptics",hyper ? -59 : -102,game.haptics,()->{
                game.haptics=!game.haptics;
                if (game.haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                host.persist(game);
                controls();
            });
            toggle(c,"Calm effects",hyper ? -4 : -44,calm,()->{
                calm=!calm;
                host.persist(game);
                controls();
            });
            button(c,"Resume",hyper ? 53 : 28,true,()->setPage(Page.PLAY));
            button(c,switchLabel(),hyper ? 110 : 91,false,this::switchMode);
            button(c,"How to play",hyper ? 167 : 154,false,this::help);
            button(c,"Restart",hyper ? 224 : 217,false,()->setPage(Page.CONFIRM));
        } else if (page==Page.CONFIRM) {
            if (c!=null) {
                art.label("This ends your current run.",200,y+109,17,SOFT,MED,296);
                art.label("Your best score stays.",200,y+136,17,SOFT,MED,296);
            } else add("This ends your current run. Your best score stays.",200,y+120,290,60,null);
            button(c,"Keep playing",46,true,()->setPage(Page.PLAY));
            button(c,"Start a new run",112,false,this::startOver);
        } else if (page==Page.OVER) {
            String result="Best  "+bestText+"     ·     Lines  "+linesText;
            if (c!=null) {
                art.label("No remaining piece fits.",200,y+86,17,SOFT,MED,280);
                art.label(scoreText,200,y+153,51,WHITE,STRONG,268);
                art.label(result,200,y+204,17,GOLD,BOLD,290);
            } else add("No remaining piece fits. Score "+scoreText+". "+result,200,y+148,290,148,null);
            button(c,"Play again",63,true,this::startOver);
            button(c,switchLabel(),129,false,this::switchMode);
        } else {
            String[][] rules={
                {"Place a piece", "Drag it above your finger, or tap it", "then tap a dot for its top left."},
                {"Make a line", "A full row or column disappears.", "Crossing lines clear together."},
                {"Count your points", "Each tile earns 1. One line adds 10,", "two add 40, three add 90 (10 × lines²)."},
                {"Build a combo", "Clear on consecutive moves to", "multiply the line bonus by your streak."},
                {"Play at your pace", "Use all three to draw again. Play ends", "only when no remaining piece fits."}
            };
            if (game.hyper) {
                rules[0]=new String[]{"Place a piece", "Drag or tap a piece, then tap a dot.", "Gold stars mark line clears."};
                rules[1]=new String[]{"Make a line", "Fill a whole row or column to clear it.", "Crossing lines clear together."};
                rules[4]=new String[]{"Deal three more", "New trays favor pieces that fit.", "Play ends when none left can fit."};
                rules[3]=new String[]{"Chain clears", "Your streak multiplies the bonus.", "Two moves without a clear reset it."};
            }
            for (int i=0;i<rules.length;i++) {
                float line=y+96+i*80;
                String[] group=rules[i];
                if (c!=null) {
                    art.label(group[0],200,line,17,ICE,BOLD,294);
                    art.label(group[1],200,line+24,15,SOFT,MED,302);
                    art.label(group[2],200,line+44,15,SOFT,MED,302);
                } else add(String.join(" ",group),200,line+22,300,70,null);
            }
            button(c,"Got it",232,true,()->setPage(beforeHelp));
        }
    }
}
