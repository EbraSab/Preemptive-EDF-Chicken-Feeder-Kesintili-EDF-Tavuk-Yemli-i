/** Bir tavuk = bir iş parçacığı. Alanlar yalnızca FeederMonitor kilidi altında değişir. */
public class Chicken extends Thread {
    public enum State { TOK, ACIKTI, YIYOR, OLU }

    final int id, c, t, s;       // C: doyma, T: tokluk, S: açlık eşiği (sn)
    State state = State.TOK;
    int tier = 0; // 0: kabul edilen, 1: yük atılan (düşük öncelik)
    int satLeft, eaten, deadline; // kalan tokluk, yenen süre, mutlak deadline
    private final FeederMonitor monitor;

    Chicken(int id, int c, int t, int s, FeederMonitor monitor) {
        super("Tavuk-" + id);
        this.id = id; this.c = c; this.t = t; this.s = s;
        this.satLeft = t;
        this.monitor = monitor;
        setDaemon(true);
    }

    @Override public void run() {
        try {
            int seen = 0;
            while ((seen = monitor.awaitTick(this, seen)) >= 0) { }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Bir saniyelik yaşam: yeme, tokluk tüketme veya açlıktan ölme. */
    void step(int now) {
        switch (state) {
            case YIYOR -> { if (++eaten >= c) becomeFull(t); }
            case TOK -> { if (--satLeft <= 0) { state = State.ACIKTI; deadline = now + s; } }
            case ACIKTI -> { if (now >= deadline) state = State.OLU; }
            case OLU -> { }
        }
    }

    void becomeFull(int duration) { state = State.TOK; satLeft = duration; eaten = 0; }

    /** Doygunluk yüzdesi: +100 tam tok, -100 açlıktan ölüm. */
    double saturation(int now) {
        return switch (state) {
            case TOK -> 100.0 * satLeft / t;
            case YIYOR -> 100.0 * eaten / c;
            case ACIKTI -> -100.0 * (s - (deadline - now)) / s;
            case OLU -> -100;
        };
    }
}
