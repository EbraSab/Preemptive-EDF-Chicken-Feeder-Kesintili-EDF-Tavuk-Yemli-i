import java.util.*;
import java.util.concurrent.locks.*;

/** Yemlik monitörü ve kesintili EDF çizelgeleyici. */
public class FeederMonitor {
    public static final int CAPACITY = 3, DURATION = 90;
    private static final Comparator<Chicken> EDF =
            Comparator.<Chicken>comparingInt(x -> x.tier).thenComparingInt(x -> x.deadline).thenComparingInt(x -> x.id);

    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition tickStarted = lock.newCondition();
    private final Condition tickDone = lock.newCondition();
    final List<Chicken> chickens = new ArrayList<>();
    private final Set<Chicken> eating = new HashSet<>();
    final double[][] history = new double[10][DURATION + 1];
    final List<String> log = new ArrayList<>();
    final int[] preempted = new int[10], minSlack = new int[10];
    private int now = 0, pending = 0;
    private boolean finished = false;

    FeederMonitor(int[][] data, boolean startHungry) {
        for (int i = 0; i < data.length; i++) {
            Chicken ch = new Chicken(i, data[i][0], data[i][1], data[i][2], this);
            if (startHungry) { ch.state = Chicken.State.ACIKTI; ch.deadline = ch.s; }
            chickens.add(ch);
            minSlack[i] = ch.s;
        }
        admit();
        schedule();
        record();
        chickens.forEach(Thread::start);
    }

    /** Kabul denetimi: u = C/(C+T) küçük olanlardan başlayarak toplam <= CAPACITY olana dek kabul et. */
    private void admit() {
        List<Chicken> order = new ArrayList<>(chickens);
        order.sort(Comparator.comparingDouble(x -> (double) x.c / (x.c + x.t)));
        double sum = 0;
        for (Chicken x : order) {
            double u = (double) x.c / (x.c + x.t);
            if (sum + u <= CAPACITY) { sum += u; x.tier = 0; } else x.tier = 1;
        }
    }

    /** Tavuk iş parçacığı yeni saniyeyi bekler, adımını atar ve bildirir. */
    int awaitTick(Chicken ch, int seen) throws InterruptedException {
        lock.lock();
        try {
            while (now == seen && !finished) tickStarted.await();
            if (finished) return -1;
            ch.step(now);
            if (--pending == 0) tickDone.signal();
            return now;
        } finally { lock.unlock(); }
    }

    /** Saati 1 sn ilerletir; tüm tavuklar bitince çizelgeleme yapar. */
    boolean tick() throws InterruptedException {
        lock.lock();
        try {
            if (now >= DURATION) { finished = true; tickStarted.signalAll(); return false; }
            now++;
            pending = chickens.size();
            tickStarted.signalAll();
            while (pending > 0) tickDone.await();
            schedule();
            record();
            return true;
        } finally { lock.unlock(); }
    }

    /** Kesintili EDF: en yakın deadline masaya, gerekirse en uzak olan kovulur. */
    private void schedule() {
        eating.removeIf(x -> x.state != Chicken.State.YIYOR);
        PriorityQueue<Chicken> ready = new PriorityQueue<>(EDF);
        for (Chicken x : chickens) if (x.state == Chicken.State.ACIKTI) ready.add(x);
        while (!ready.isEmpty()) {
            Chicken urgent = ready.peek();
            if (eating.size() == CAPACITY) {
                Chicken victim = Collections.max(eating, EDF);
                if (EDF.compare(urgent, victim) >= 0) break;
                eating.remove(victim);
                preempted[victim.id]++;
                int gained = Math.max(1, (int) Math.round((double) victim.t * victim.eaten / victim.c));
                log.add(now + " sn: Tavuk " + urgent.id + ", Tavuk " + victim.id
                        + " yerine geçti (kazanılan tokluk " + gained + " sn)");
                victim.becomeFull(gained);
            }
            ready.poll();
            urgent.state = Chicken.State.YIYOR;
            eating.add(urgent);
        }
    }

    private void record() {
        for (Chicken x : chickens) {
            history[x.id][now] = x.saturation(now);
            if (x.state == Chicken.State.ACIKTI) minSlack[x.id] = Math.min(minSlack[x.id], x.deadline - now);
            if (x.state == Chicken.State.OLU && history[x.id][now - 1] > -100) {
                minSlack[x.id] = 0;
                log.add(now + " sn: Tavuk " + x.id + " ÖLDÜ");
            }
        }
    }

    /** Arayüz kilidi tutarak tutarlı bir anlık görüntü okur. */
    void read(java.util.function.IntConsumer reader) {
        lock.lock();
        try { reader.accept(now); } finally { lock.unlock(); }
    }
}
