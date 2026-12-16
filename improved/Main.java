import java.awt.*;
import javax.swing.*;

public class Main {
    static int[][] data(int scenario) {
        if (scenario == 5)                           // demo senaryosu: C, T, S
            return new int[][] { {14,5,6}, {6,5,4}, {12,6,7}, {5,5,3}, {15,4,6},
                    {7,6,4}, {10,4,3}, {4,4,3}, {12,5,5}, {7,5,4} };
        int[][] d = { {15,20,25}, {4,15,6}, {12,25,22}, {5,12,7}, {15,30,28},
                {6,18,8}, {10,22,15}, {3,10,4}, {14,28,24}, {7,19,10} };
        if (scenario == 2 || scenario == 4) { d[0][2] = 10; d[2][2] = 11; d[8][2] = 12; }
        return d;
    }

    public static void main(String[] args) throws Exception {
        int scenario = args.length > 0 ? Integer.parseInt(args[0]) : 1;
        FeederMonitor m = new FeederMonitor(data(scenario), scenario >= 3);
        
        if (args.length > 1) {                       // hızlı konsol testi
            while (m.tick()) { }
            m.log.forEach(System.out::println);
            for (int i = 0; i < 10; i++)
                System.out.println("OZET " + i + " durum=" + m.chickens.get(i).state
                        + " minKalan=" + m.minSlack[i] + " kovulma=" + m.preempted[i]);
            return;
        }

        JFrame f = new JFrame("EDF Tavuk Yemliği - Senaryo " + scenario);
        JPanel grid = new JPanel(new GridLayout(2, 5, 6, 6));
        JLabel clock = new JLabel("Süre: 0 / 90 sn", SwingConstants.CENTER);
        
        JPanel[] cards = new JPanel[10];
        JLabel[] labels = new JLabel[10];
        JProgressBar[][] bars = new JProgressBar[10][3];
        String[] names = { "Yeme(C)", "Tokluk(T)", "Ölüme kalan(S)" };

        for (int i = 0; i < 10; i++) {
            // GridBagLayout kullanıyoruz ki bileşenler hücre içinde ortalanabilsin ve stretching olmasın
            cards[i] = new JPanel(new GridBagLayout());
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.gridx = 0;
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.insets = new Insets(2, 2, 2, 2); // Bileşenler arası boşluk

            gbc.gridy = 0;
            cards[i].add(labels[i] = new JLabel("", SwingConstants.CENTER), gbc);

            for (int k = 0; k < 3; k++) {
                gbc.gridy = k + 1;
                bars[i][k] = new JProgressBar(0, 1000);
                bars[i][k].setStringPainted(true);
                
                // --- Durum barları ---
                bars[i][k].setPreferredSize(new Dimension(240, 30)); // İstenilen genişlik ve ince yükseklik
                bars[i][k].setMaximumSize(new Dimension(Short.MAX_VALUE, 30)); // Dikeyde büyümesini engeller
                
                cards[i].add(bars[i][k], gbc);
            }
            grid.add(cards[i]);
        }

        Runnable refresh = () -> m.read(now -> {
            clock.setText("Süre: " + now + " / 90 sn");
            for (Chicken c : m.chickens) {
                int i = c.id;
                labels[i].setText("Tavuk " + i + ": " + switch (c.state) {
                    case TOK -> "TOK"; case YIYOR -> "YİYOR"; case ACIKTI -> "ACIKTI"; case OLU -> "ÖLÜ"; });
                cards[i].setBackground(switch (c.state) {
                    case TOK -> new Color(150, 220, 150); case YIYOR -> new Color(150, 195, 255);
                    case ACIKTI -> new Color(255, 200, 110); case OLU -> new Color(230, 100, 100); });
                
                int left = c.state == Chicken.State.OLU ? 0
                        : c.state == Chicken.State.TOK ? c.s : c.deadline - now;
                int[][] v = { {c.eaten, c.c}, {c.state == Chicken.State.TOK ? c.satLeft : 0, c.t},
                        {Math.max(0, left), c.s} };
                
                for (int k = 0; k < 3; k++) {
                    bars[i][k].setValue(1000 * v[k][0] / v[k][1]);
                    bars[i][k].setString(names[k] + " " + v[k][0] + "/" + v[k][1]);
                }
            }
        });

        f.add(clock, BorderLayout.NORTH);
        f.add(grid);
        f.setSize(1100, 450);
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        
        SwingUtilities.invokeAndWait(() -> { refresh.run(); f.setVisible(true); });
        
        long next = System.currentTimeMillis();
        while (true) {
            next += 1000;
            Thread.sleep(Math.max(0, next - System.currentTimeMillis()));
            if (!m.tick()) break;
            SwingUtilities.invokeLater(refresh);
        }
        
        SwingUtilities.invokeLater(() -> {
            JFrame g = new JFrame("Zaman / Doygunluk Grafiği");
            g.add(new ChartPanel(m.history));
            g.pack();
            g.setVisible(true);
        });
    }
}