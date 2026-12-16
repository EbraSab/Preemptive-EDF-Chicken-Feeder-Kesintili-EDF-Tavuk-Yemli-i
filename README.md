# Preemptive EDF Chicken Feeder / Kesintili EDF Tavuk Yemliği

**🇬🇧 English** · [🇹🇷 Türkçe](#-türkçe)

---

## 🇬🇧 English

A real-time systems course project (Istanbul Sabahattin Zaim University). Ten chickens, each running as its own Java `Thread`, compete for a feeder that holds at most **3** chickens at a time. The feeder is a **monitor** that acts as a **preemptive Earliest Deadline First (EDF)** scheduler: the hungry chicken closest to starvation gets a seat, and if the feeder is full, the seated chicken with the *furthest* deadline is kicked out and keeps a proportional amount of satiety. A Swing GUI shows the farm live, and after 90 simulated seconds a satiety-over-time chart is drawn.

> Full technical report (Turkish): [`docs/Report_TR.pdf`](docs/Report_TR.pdf)

### Model

Each chicken *i* has three parameters (seconds):

| Symbol | Meaning |
|---|---|
| **C** | Time at the feeder needed to become fully full |
| **T** | Time a full chicken stays full before getting hungry again |
| **S** | Time a hungry chicken can survive without eating (its deadline is `now + S`) |

- States: `TOK` (full) → `ACIKTI` (hungry) → `YIYOR` (eating) → `TOK`; a hungry chicken that reaches its deadline becomes `OLU` (dead).
- **EDF:** among hungry chickens the one with the earliest absolute deadline is served first.
- **Preemption:** if the feeder is full and a hungry chicken's deadline is *strictly* earlier than that of some seated chicken, the seated chicken with the latest deadline is evicted.
- **Proportional satiety:** an evicted chicken becomes full for `max(1, round(T · eaten / C))` seconds.
- Deaths never stop the simulation. Time resolution is 1 second, total duration 90 s.

### Project structure

```
src/        Original implementation (plain preemptive EDF)
improved/   Prototype with admission control / load shedding (see below)
docs/       Report (PDF) and images
```

| File | Role |
|---|---|
| `Chicken.java` | One chicken = one thread; state machine and saturation percentage |
| `FeederMonitor.java` | Shared feeder + scheduler: `ReentrantLock` (fair), two `Condition`s, EDF, preemption, recording |
| `Main.java` | Scenarios, Swing GUI (10 panels, 3 progress bars each), 1-second clock, console test mode |
| `ChartPanel.java` | −100 %…+100 % satiety chart, 10 colours, 0–90 s |

### Concurrency design

- One **fair `ReentrantLock`** protects all shared state (critical section = the monitor).
- `Condition tickStarted`: chickens wait for the next second; the clock wakes them all with `signalAll()`.
- `Condition tickDone`: the clock waits until the last chicken has finished its step (`pending == 0`), acting as a barrier. Only then `schedule()` runs, so scheduling always sees a consistent state.
- A `now`/`seen` epoch counter prevents spurious wake-ups and double steps. Results are **deterministic**: repeated runs give identical output.

### Build & run

Requires **Java 14+** (switch expressions). GUI needs a display; the console mode does not.

```bash
cd src                       # or: cd improved
javac -encoding UTF-8 *.java

java Main 1                  # GUI, scenario 1 (90 s, chart opens at the end)
java -Dstdout.encoding=UTF-8 Main 5 x   # fast console test, no GUI, no waiting
```

> The window is 1100 px wide; on some systems the 240 px progress bars get truncated. Change `f.setSize(1100, 450)` to `f.setSize(1300, 450)` in `Main.java` if so.

### Scenarios

| # | Data | Start | Chickens lost |
|---|---|---|---|
| 1 | Assignment data set | all full | 0 |
| 2 | Same, but S₀=10, S₂=11, S₈=12 | all full | 0 |
| 3 | Assignment data set | all hungry at t=0 | 0 |
| 4 | S₀=10, S₂=11, S₈=12 | all hungry at t=0 | **2** (chicken 8 @12 s, chicken 7 @17 s) |
| 5 | Overloaded demo set (below) | all hungry at t=0 | **7** |

Scenario 5 data (`C, T, S`): `{14,5,6} {6,5,4} {12,6,7} {5,5,3} {15,4,6} {7,6,4} {10,4,3} {4,4,3} {12,5,5} {7,5,4}`

<p align="center">
  <img src="docs/images/gui-scenario4.png" width="80%" alt="GUI, scenario 4"><br>
  <em>Live GUI (scenario 4, t = 19 s). Red = dead, blue = eating, green = full, orange = hungry.</em>
</p>

<p align="center">
  <img src="docs/images/scenario1-chart.png" width="80%" alt="Scenario 1 chart"><br>
  <em>Scenario 1: satiety over 90 s. Nobody dies although the nominal load is 2.99 of 3.</em>
</p>

### Why 7 chickens die in scenario 5

1. **Overload.** Σ C/(C+T) = 6.28 while capacity is 3. Only a set with Σ C/(C+T) ≤ 3 can be sustained, at most **5 chickens**.
2. **Critical instant.** All 10 chickens are hungry at t=0 with deadlines of 3–7 s; demand in [0, 7] is 92 s of feeding against 21 s of capacity.
3. **Long-C chickens hog seats.** A seated chicken keeps its old (earlier) absolute deadline, so newcomers cannot preempt it; chickens 6, 8 and 0 hold seats for 10–14 s while others starve.
4. **EDF saves the wrong chickens.** It keeps the three heaviest chickens (0, 6, 8) alive, although five light ones (7, 3, 5, 1, 9) could have been sustained.
5. **One-second edge effect.** The death check runs before scheduling, so a chicken can die in the very second a seat is freed (chickens 1, 5, 9 at t=4; chicken 7 at t=79).

<p align="center">
  <img src="docs/images/scenario5-chart.png" width="80%" alt="Scenario 5 chart"><br>
  <em>Scenario 5 with plain EDF: only chickens 0, 6, 8 survive.</em>
</p>

### Improvement prototype (`improved/`)

`improved/FeederMonitor.java` adds **admission control**: chickens are sorted by `u = C/(C+T)` and admitted while the sum stays ≤ capacity; the rest get a lower priority tier (load shedding) and are fed only with leftover seats. The EDF comparator becomes `(tier, deadline, id)`.

| Scenario | Plain EDF (`src/`) | Admission control (`improved/`) |
|---|---|---|
| 1, 2, 3 | 0 deaths | 0 deaths |
| 4 | 2 deaths | 2 deaths |
| 5 | **7 deaths**, avg. 2.55 seats busy | **5 deaths**, avg. 2.84 seats busy |

Admission by utilization is necessary but not sufficient: two admitted chickens (5 and 9) still die at t=4 because of the initial burst. A processor-demand test and a "remaining eating time" / least-laxity criterion are the next steps (see the report, sections 6–7).

<p align="center">
  <img src="docs/images/scenario5-improved-chart.png" width="80%" alt="Scenario 5 improved chart"><br>
  <em>Scenario 5 with admission control: five chickens survive.</em>
</p>

### Complexity

One scheduling round is O(N log N + N·K) (N = 10 chickens, K = 3 seats); the 90-second run costs O(D · N log N). Memory is O(N) plus O(N·D) for the history.

### References

1. C. L. Liu and J. W. Layland, "Scheduling algorithms for multiprogramming in a hard-real-time environment," *J. ACM*, vol. 20, no. 1, pp. 46–61, 1973.
2. G. C. Buttazzo, *Hard Real-Time Computing Systems*, 3rd ed. New York, NY, USA: Springer, 2011.
3. B. Goetz et al., *Java Concurrency in Practice*. Upper Saddle River, NJ, USA: Addison-Wesley, 2006.
4. Oracle, "ReentrantLock and Condition," *Java SE API Documentation*. Accessed: Dec. 3, 2026.
5. E. Sarri, "real-time-scheduling-simulator," GitHub repository, 2025. [Online]. Available: https://github.com/edoardosarri24/real-time-scheduling-simulator. Accessed: Dec. 7, 2026.
6. elzoughby, "EDF-scheduling: Earliest-Deadline-First scheduling implementation in Java and JavaFX," GitHub repository, 2017. [Online]. Available: https://github.com/elzoughby/EDF-scheduling. Accessed: Dec. 8, 2026.
7. G. Saraswat, "Real-Time-Schedular: A Java-based real-time preemptive scheduler with a Swing GUI," GitHub repository, 2025. [Online]. Available: https://github.com/gokulsaraswat/Real-Time-Schedular. Accessed: Dec. 8, 2026.
8. Baeldung, "The Dining Philosophers Problem in Java," 2017. [Online]. Available: https://www.baeldung.com/java-dining-philoshophers. Accessed: Dec. 8, 2026.

### Authors

`Ibrahim Sabah Noori ALTEKREETI` · Course: Real-Time Programming · Istanbul Sabahattin Zaim University · 2026–2027 Fall

---

## 🇹🇷 Türkçe

[🇬🇧 English](#-english)

Gerçek Zamanlı Sistemler dersi proje ödevi (İstanbul Sabahattin Zaim Üniversitesi). Her biri ayrı bir Java `Thread`'i olan 10 tavuk, aynı anda en çok **3** tavuğun yiyebildiği bir yemlik için yarışır. Yemlik, **kesintili (preemptive) Earliest Deadline First (EDF)** çizelgeleyici gibi davranan bir **monitördür**: ölmesine en az süre kalan aç tavuk masaya alınır; masa doluysa deadline'ı en uzak olan tavuk kovulur ve yediği süreyle orantılı tokluk kazanır. Swing arayüzü çiftliği canlı gösterir; 90 simülasyon saniyesi sonunda zaman/doygunluk grafiği çizilir.

> Ayrıntılı teknik rapor: [`docs/Report_TR.pdf`](docs/Report_TR.pdf)

### Model

Her tavuğun üç parametresi vardır (saniye):

| Simge | Anlamı |
|---|---|
| **C** | Tam doymak için yemlikte kalınması gereken süre |
| **T** | Tam tok bir tavuğun yeniden acıkana kadar geçirdiği süre |
| **S** | Aç tavuğun yemeden dayanabileceği süre (deadline = `şimdi + S`) |

- Durumlar: `TOK` → `ACIKTI` → `YIYOR` → `TOK`; deadline'a ulaşan aç tavuk `OLU` (ölü) olur.
- **EDF:** Bekleyenler arasında mutlak deadline'ı en yakın olan önce alınır.
- **Kesinti:** Masa doluysa ve aç tavuğun deadline'ı masadaki bir tavuğunkinden **kesinlikle daha yakınsa**, deadline'ı en uzak olan masadaki tavuk kovulur.
- **Orantılı tokluk:** Kovulan tavuk `max(1, round(T · yenen / C))` saniye tok kalır.
- Ölümler simülasyonu durdurmaz. Zaman çözünürlüğü 1 sn, toplam süre 90 sn.

### Proje yapısı

```
src/        Orijinal gerçekleştirim (düz kesintili EDF)
improved/   Kabul denetimli / yük atan prototip (aşağıya bakınız)
docs/       Rapor (PDF) ve görseller
```

| Dosya | Görevi |
|---|---|
| `Chicken.java` | Bir tavuk = bir iş parçacığı; durum makinesi ve doygunluk yüzdesi |
| `FeederMonitor.java` | Paylaşılan yemlik + çizelgeleyici: adil `ReentrantLock`, iki `Condition`, EDF, kesinti, kayıt |
| `Main.java` | Senaryolar, Swing arayüzü (10 panel, her birinde 3 çubuk), 1 sn'lik saat, konsol test kipi |
| `ChartPanel.java` | −%100…+%100 doygunluk grafiği, 10 renk, 0–90 sn |

### Eşzamanlılık tasarımı

- Tek bir **adil `ReentrantLock`** tüm paylaşılan durumu korur (kritik alan = monitör).
- `Condition tickStarted`: Tavuklar bir sonraki saniyeyi bekler; saat hepsini `signalAll()` ile uyandırır.
- `Condition tickDone`: Saat, son tavuk adımını bitirene kadar (`pending == 0`) bekler; bu bir bariyerdir. `schedule()` ancak bundan sonra çalışır, böylece çizelgeleme her zaman tutarlı durumu görür.
- `now`/`seen` dönem sayacı sahte uyanmaları ve çift adımı önler. Sonuçlar **deterministiktir**: tekrar çalıştırmalarda çıktı aynıdır.

### Derleme ve çalıştırma

**Java 14+** gerekir (`switch` ifadeleri). Arayüz için ekran gerekir, konsol kipi için gerekmez.

```bash
cd src                       # veya: cd improved
javac -encoding UTF-8 *.java

java Main 1                  # Arayüz, senaryo 1 (90 sn, sonunda grafik açılır)
java -Dstdout.encoding=UTF-8 Main 5 x   # hızlı konsol testi, arayüzsüz, beklemesiz
```

> Pencere 1100 px genişliğindedir; bazı sistemlerde 240 px'lik çubuklar kısalabilir. Öyleyse `Main.java` içinde `f.setSize(1100, 450)` satırını `f.setSize(1300, 450)` yapın.

### Senaryolar

| # | Veri | Başlangıç | Ölen tavuk |
|---|---|---|---|
| 1 | Ödevdeki veri seti | hepsi tok | 0 |
| 2 | Aynı, ancak S₀=10, S₂=11, S₈=12 | hepsi tok | 0 |
| 3 | Ödevdeki veri seti | t=0'da hepsi aç | 0 |
| 4 | S₀=10, S₂=11, S₈=12 | t=0'da hepsi aç | **2** (Tavuk 8 @12 sn, Tavuk 7 @17 sn) |
| 5 | Aşırı yüklü demo veri seti (aşağıda) | t=0'da hepsi aç | **7** |

Senaryo 5 verisi (`C, T, S`): `{14,5,6} {6,5,4} {12,6,7} {5,5,3} {15,4,6} {7,6,4} {10,4,3} {4,4,3} {12,5,5} {7,5,4}`

### Senaryo 5'te neden 7 tavuk ölüyor?

1. **Aşırı yük.** Σ C/(C+T) = 6,28 iken kapasite 3'tür. Yalnızca Σ C/(C+T) ≤ 3 olan bir küme sürdürülebilir; bu en çok **5 tavuktur**.
2. **Kritik an.** t=0'da 10 tavuk aç, deadline'lar 3–7 sn; [0, 7] aralığında 92 sn yeme talebine karşılık 21 sn kapasite vardır.
3. **Uzun C'li tavuklar yuvaları tutar.** Masadaki tavuk eski (küçük) deadline'ını korur, bu yüzden yeni gelenler onu kesemez; Tavuk 6, 8 ve 0 yuvaları 10–14 sn işgal eder.
4. **EDF yanlış tavukları kurtarır.** En ağır üç tavuğu (0, 6, 8) yaşatır, oysa beş hafif tavuk (7, 3, 5, 1, 9) sürdürülebilirdi.
5. **1 saniyelik kenar etkisi.** Ölüm kontrolü çizelgelemeden önce çalıştığı için tavuk, yuvanın boşaldığı saniyede ölebilir (Tavuk 1, 5, 9 t=4'te; Tavuk 7 t=79'da).

### İyileştirme prototipi (`improved/`)

`improved/FeederMonitor.java` **kabul denetimi** ekler: tavuklar `u = C/(C+T)` değerine göre sıralanır ve toplam kapasiteyi aşmayana kadar kabul edilir; kalanlar daha düşük öncelik sınıfına alınır (yük atma) ve yalnızca boş yuva kalırsa beslenir. EDF karşılaştırıcısı `(sınıf, deadline, id)` olur.

| Senaryo | Düz EDF (`src/`) | Kabul denetimi (`improved/`) |
|---|---|---|
| 1, 2, 3 | 0 ölüm | 0 ölüm |
| 4 | 2 ölüm | 2 ölüm |
| 5 | **7 ölüm**, ort. 2,55 yuva dolu | **5 ölüm**, ort. 2,84 yuva dolu |

Kullanım oranına dayalı kabul gerekli ama yeterli değildir: kabul edilen iki tavuk (5 ve 9) başlangıç yığılması yüzünden t=4'te yine ölür. Sonraki adımlar işlemci-talebi (processor demand) testi ve “kalan yeme süresi” / en az gevşeklik (LLF) ölçütüdür (rapor, bölüm 6–7).

### Karmaşıklık

Bir çizelgeleme turu O(N log N + N·K) (N = 10 tavuk, K = 3 yuva); 90 saniyelik koşu O(D · N log N). Bellek O(N) ve geçmiş için O(N·D).

### Kaynakça

1. C. L. Liu ve J. W. Layland, "Scheduling algorithms for multiprogramming in a hard-real-time environment," *J. ACM*, c. 20, s. 1, ss. 46–61, 1973.
2. G. C. Buttazzo, *Hard Real-Time Computing Systems*, 3. bs. New York, NY, USA: Springer, 2011.
3. B. Goetz vd., *Java Concurrency in Practice*. Upper Saddle River, NJ, USA: Addison-Wesley, 2006.
4. Oracle, "ReentrantLock and Condition," *Java SE API Documentation*. Erişim Tarihi: 03.12.2026.
5. E. Sarri, "real-time-scheduling-simulator," GitHub deposu, 2025. [Çevrimiçi]. Erişim: https://github.com/edoardosarri24/real-time-scheduling-simulator. Erişim Tarihi: 07.12.2026.
6. elzoughby, "EDF-scheduling: Earliest-Deadline-First scheduling implementation in Java and JavaFX," GitHub deposu, 2017. [Çevrimiçi]. Erişim: https://github.com/elzoughby/EDF-scheduling. Erişim Tarihi: 08.12.2026.
7. G. Saraswat, "Real-Time-Schedular: A Java-based real-time preemptive scheduler with a Swing GUI," GitHub deposu, 2025. [Çevrimiçi]. Erişim: https://github.com/gokulsaraswat/Real-Time-Schedular. Erişim Tarihi: 08.12.2026.
8. Baeldung, "The Dining Philosophers Problem in Java," 2017. [Çevrimiçi]. Erişim: https://www.baeldung.com/java-dining-philoshophers. Erişim Tarihi: 08.12.2026.

### Yazar

`Ibrahim Sabah Noori ALTEKREETI` · Ders: Gerçek Zamanlı Programlama · İstanbul Sabahattin Zaim Üniversitesi · 2026–2027 Güz
