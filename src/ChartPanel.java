import java.awt.*;
import javax.swing.JPanel;

/** 0-90 sn doygunluk grafiği (-100 ... +100). */
public class ChartPanel extends JPanel {
    private static final Color[] COLORS = { Color.RED, Color.BLUE, new Color(0, 140, 0), Color.ORANGE,
            Color.MAGENTA, new Color(0, 160, 170), Color.BLACK, new Color(140, 80, 20),
            new Color(120, 0, 180), Color.GRAY };
    private final double[][] h;

    ChartPanel(double[][] history) { h = history; setBackground(Color.WHITE); setPreferredSize(new Dimension(1100, 600)); }

    @Override protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        int l = 60, top = 30, w = getWidth() - 170, ht = getHeight() - 80;
        for (int v = -100; v <= 100; v += 25) {
            int y = top + (100 - v) * ht / 200;
            g.setColor(v == 0 ? Color.DARK_GRAY : new Color(225, 225, 225));
            g.drawLine(l, y, l + w, y);
            g.setColor(Color.BLACK);
            g.drawString(v + "%", 15, y + 4);
        }
        for (int s = 0; s <= 90; s += 10) g.drawString("" + s, l + s * w / 90 - 5, top + ht + 18);
        g.drawString("Zaman (sn)", l + w / 2, top + ht + 40);
        g.drawString("Doygunluk (%)", 10, 18);
        g.setStroke(new BasicStroke(1.8f));
        for (int i = 0; i < h.length; i++) {
            g.setColor(COLORS[i]);
            for (int s = 1; s <= 90; s++)
                g.drawLine(l + (s - 1) * w / 90, top + (int) ((100 - h[i][s - 1]) * ht / 200),
                        l + s * w / 90, top + (int) ((100 - h[i][s]) * ht / 200));
            g.fillRect(l + w + 20, top + i * 22, 14, 14);
            g.drawString("Tavuk " + i, l + w + 40, top + i * 22 + 12);
        }
    }
}
