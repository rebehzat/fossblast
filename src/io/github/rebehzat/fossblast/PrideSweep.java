package io.github.rebehzat.fossblast;

/** One transient accent, timed independently of the most recent placement. */
final class PrideSweep {
    static final int DURATION=760, PEAK=DURATION/2, COOLDOWN=2400;
    static final float FEATHER=.55f;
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

    static float strength(int age) {
        if (age<=0 || age>=DURATION) return 0;
        float t=Math.min(age,DURATION-age)/(float)PEAK;
        return t*t*(3-2*t);
    }

    // Stop the leading edge beyond the right margin before the fade-out.
    static float front(int age) {
        return (1+FEATHER)*Math.min(1,Math.max(0,age)/(float)PEAK);
    }
}
