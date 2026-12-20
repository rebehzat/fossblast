package io.github.rebehzat.fossblast;

/** One transient accent, timed independently of the most recent placement. */
final class PrideSweep {
    static final int DURATION=1350, COOLDOWN=5200;
    // Six equal stripes and one feather at each end, in fractions of the usable height.
    static final float STRIPE=.05f, HEIGHT=8*STRIPE;
    private long started=-DURATION, nextAllowed;

    boolean trigger(long now,boolean hyper,int lines,int combo,boolean motion) {
        if (!hyper || !motion) {
            cancel();
            return false;
        }
        // A grace move may keep a big combo alive, but it isn't a clear.
        if (lines<1 || (lines<2 && combo<3) || now<nextAllowed) return false;
        started=now;
        nextAllowed=now+COOLDOWN;
        return true;
    }

    // Leaving play ends the sweep without shortening its cooldown.
    void cancel() { started=-DURATION; }

    int elapsed(long now) {
        long age=now-started;
        return age>=0 && age<DURATION ? (int)age : -1;
    }

    // A single translation. Even the feathered edges start and end offscreen.
    static float top(int age) {
        if (age<=0) return -HEIGHT;
        if (age>=DURATION) return 1;
        return (1+HEIGHT)*age/DURATION-HEIGHT;
    }
}
