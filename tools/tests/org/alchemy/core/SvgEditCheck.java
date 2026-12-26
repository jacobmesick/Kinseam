package org.alchemy.core;

import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.Robot;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;

/** Choosing an SVG for a node, and dropping one: undo, wrong files, slow files, the keyboard, and a real drag */
public class SvgEditCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static <T> T swing(Callable<T> c) throws Exception {
        FutureTask<T> t = new FutureTask<T>(c);
        SwingUtilities.invokeAndWait(t);
        return t.get();
    }

    static File file(File dir, String name, String text) throws Exception {
        File f = new File(dir, name);
        FileOutputStream o = new FileOutputStream(f);
        o.write(text.getBytes("UTF-8"));
        o.close();
        return f;
    }

    static final class Files implements Transferable {

        final List<File> l;

        Files(File... f) {
            l = Arrays.asList(f);
        }

        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.javaFileListFlavor};
        }

        public boolean isDataFlavorSupported(DataFlavor f) {
            return DataFlavor.javaFileListFlavor.equals(f);
        }

        public Object getTransferData(DataFlavor f) {
            return l;
        }
    }

    static NodeCanvasCheck.Desk d;

    static AlcDrawing drawing(final String id) throws Exception {
        return swing(new Callable<AlcDrawing>() {

            public AlcDrawing call() {
                AlcGraph.Node n = d.e.graph().node(id);
                return n == null ? null : n.drawing;
            }
        });
    }

    static String said() throws Exception {
        return swing(new Callable<String>() {

            public String call() {
                return d.e.said();
            }
        });
    }

    /** wait until the status line has these words */
    static boolean says(String words) throws Exception {
        for (int i = 0; i < 200; i++) {
            if (said().contains(words)) {
                return true;
            }
            Thread.sleep(20);
        }
        System.out.println("     it says: " + said());
        return false;
    }

    static boolean drop(final Point p, final File... f) throws Exception {
        return swing(new Callable<Boolean>() {

            public Boolean call() {
                return d.c.dropFiles(Arrays.asList(f), p);
            }
        });
    }

    static int nodes() throws Exception {
        return swing(new Callable<Integer>() {

            public Integer call() {
                return d.e.graph().nodes.size();
            }
        });
    }

    static Point title(final String id) throws Exception {
        return swing(new Callable<Point>() {

            public Point call() {
                return d.c.titleAt(id);
            }
        });
    }

    static void key(final int code) throws Exception {
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                d.key(code, 0);
            }
        });
    }

    static JFileChooser chooser() throws Exception {
        for (int i = 0; i < 200; i++) {
            JFileChooser c = swing(new Callable<JFileChooser>() {

                public JFileChooser call() {
                    for (Window w : Window.getWindows()) {
                        JFileChooser f = w.isShowing() ? in(w) : null;
                        if (f != null) {
                            return f;
                        }
                    }
                    return null;
                }
            });
            if (c != null) {
                return c;
            }
            Thread.sleep(20);
        }
        return null;
    }

    static JFileChooser in(Container c) {
        for (Component x : c.getComponents()) {
            JFileChooser f = x instanceof JFileChooser ? (JFileChooser) x : x instanceof Container ? in((Container) x) : null;
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    static void open() throws Exception {
        d = swing(new Callable<NodeCanvasCheck.Desk>() {

            public NodeCanvasCheck.Desk call() {
                return new NodeCanvasCheck.Desk(AlcGraphBrushes.START + "node s mysvg 300 300\n");
            }
        });
    }

    public static void main(String[] args) {
        Thread limit = new Thread() {

            @Override
            public void run() {
                try {
                    Thread.sleep(60000);
                } catch (InterruptedException ex) {
                    return;
                }
                System.out.println("FAIL not done after a minute");
                Runtime.getRuntime().halt(1);
            }
        };
        limit.setDaemon(true);
        limit.start();
        try {
            run();
        } catch (Throwable ex) {
            ex.printStackTrace(System.out);
            fails++;
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static final String SVG = "<svg xmlns='http://www.w3.org/2000/svg'>", RED = "<rect width='9' height='9' fill='red'/>", BLUE = "<rect x='20' width='9' height='4' fill='blue'/>";

    static void run() throws Exception {
        final File dir = java.nio.file.Files.createTempDirectory("svgedit").toFile();
        final File a = file(dir, "a.svg", SVG + RED + BLUE + RED + "</svg>"), b = file(dir, "b.svg", SVG + BLUE + "<text>no</text></svg>");
        final File png = file(dir, "c.png", "x"), broken = file(dir, "d.svg", "hello"), empty = file(dir, "e.svg", SVG + "</svg>");
        open();

        // on the node
        need(drop(title("s"), a) && says("a.svg: 3 shapes, 2 colours."), "a file dropped on the node is read, and it says what it is");
        final AlcDrawing first = drawing("s");
        need(first != null && first.name.equals("a.svg") && first.parts.size() == 3, "and is its drawing");
        need(drop(title("s"), b) && says("b.svg: 1 shape, 1 colour. Left out: text."), "another replaces it, and what was left out is said");
        final int count = nodes();
        final AlcDrawing[] was = new AlcDrawing[3];
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d.e.undo();
                was[0] = d.e.graph().node("s").drawing;
                d.e.undo();
                was[1] = d.e.graph().node("s").drawing;
                d.e.redo();
                d.e.redo();
                was[2] = d.e.graph().node("s").drawing;
            }
        });
        need(was[0] == first && was[1] == null && was[2].name.equals("b.svg"), "each is one undo step, there and back");

        // elsewhere
        need(drop(new Point(900, 420), a) && says("a.svg: 3 shapes") && nodes() == count + 1, "dropped on the empty canvas it is a new node");
        String id = d.c.selected();
        AlcNodeBox x = d.c.box(id);
        Point at = title(id);
        need(x.n.drawing != null && AlcNodes.SVG.equals(x.n.type) && Math.abs(at.x - 900) < 120 && Math.abs(at.y - 420) < 30, "there, and selected: " + at);
        need(drop(title("pen"), b) && says("b.svg: 1 shape") && nodes() == count + 2, "dropped on another kind of node it is a new node");
        AlcNodeBox n = d.c.box(d.c.selected());
        boolean clear = true;
        for (AlcGraph.Node q : d.e.graph().nodes) {
            AlcNodeBox o = d.c.box(q.id);
            clear &= q == n.n || n.n.x >= o.n.x + o.w || n.n.y >= o.n.y + o.h || n.n.x + n.w <= o.n.x || n.n.y + n.h <= o.n.y;
        }
        need(n.n.drawing.name.equals("b.svg") && clear, "beside it, covering no other");

        // files it can't use
        String text = d.text();
        need(!drop(title("s"), png) && said().equals("Drop an SVG file. This is a .png.") && d.e.refused(), "a picture is refused");
        need(!drop(title("s"), dir) && said().equals("Drop an SVG file. This is a folder."), "so is a folder");
        need(drop(title("s"), new File(dir, "gone.svg")) && says("Couldn't open gone.svg."), "a file that is gone is said");
        need(drop(title("s"), broken) && says("d.svg: This isn't an SVG file."), "and one that isn't an SVG inside");
        need(drop(new Point(900, 100), empty) && says("e.svg: "), "and one with nothing in it: " + said());
        need(d.text().equals(text), "and none of them changes anything");
        need(drop(title("s"), a, b) && says("One drawing at a time: used a.svg.") && drawing("s").name.equals("a.svg"), "of two files the first is used, and it says so");

        // slow ones: a pipe nobody has written to yet
        final File slow = new File(dir, "slow.svg");
        need(new ProcessBuilder("mkfifo", slow.getPath()).start().waitFor() == 0, "a pipe for a slow file");
        long t = System.nanoTime();
        drop(title("s"), slow);
        String now = said();
        long ms = (System.nanoTime() - t) / 1000000;
        need(ms < 50 && now.equals("Reading slow.svg..."), "the window isn't held up by a slow file: " + ms + " ms");
        need(drop(title("s"), b) && says("b.svg: 1 shape"), "a second file doesn't wait for it");
        feed(slow);
        need(drawing("s").name.equals("b.svg"), "and wins, though the slow one arrives later");
        drop(title("s"), slow);
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d.e.delete("s");
            }
        });
        text = d.text();
        feed(slow);
        need(d.text().equals(text), "a node deleted meanwhile stays deleted");
        final NodeCanvasCheck.Desk old = d;
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                old.e.undo();
            }
        });
        text = d.text();
        drop(title("s"), slow);
        final AlcGraphEdit other = new AlcGraphEdit(AlcGraph.read(AlcGraphBrushes.START + "node s mysvg 300 300\n"), new Runnable() {

            public void run() {
            }
        });
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                old.c.open(other);
            }
        });
        feed(slow);
        need(other.graph().node("s").drawing == null && GraphEditCheck.text(old.e).equals(text), "another brush opened meanwhile isn't touched, nor the first");

        // while a slider is being dragged
        open();
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d.press(d.c.controlAt("s", "size", 0.5));
                d.c.dropFiles(Arrays.asList(a), d.c.titleAt("s"));
            }
        });
        Thread.sleep(400);
        need(drawing("s") == null, "a file that arrives during a drag waits for its end");
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d.lift(d.c.controlAt("s", "size", 0.5));
            }
        });
        need(says("a.svg: 3 shapes") && drawing("s") != null, "and is there after it");
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                d.e.undo();
            }
        });
        need(drawing("s") == null, "as a step of its own");

        // keyboard, menu, reading aloud, copies
        String name = aloud();
        need(name.contains("No drawing yet. Enter chooses an SVG file"), "it is read aloud: " + name);
        key(KeyEvent.VK_ENTER);
        JFileChooser c = chooser();
        need(c != null && c.getFileFilter().accept(a) && !c.getFileFilter().accept(png), "Enter opens the chooser, for SVG files");
        pick(c, b);
        need(says("b.svg: 1 shape") && aloud().contains("Drawing b.svg, 1 shape"), "and the file is used: " + aloud());
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                NodeCanvasCheck.find(d.c.menu("s", null).getComponents(), "Choose SVG file...").doClick();
            }
        });
        c = chooser();
        need(c != null && c.getCurrentDirectory().getCanonicalFile().equals(dir.getCanonicalFile()), "right-click does too, in the folder used last");
        pick(c, a);
        need(says("a.svg: 3 shapes"), "and that is used");
        final Point row = swing(new Callable<Point>() {

            public Point call() {
                return d.c.fileAt("s");
            }
        });
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                d.press(row);
                d.lift(row);
            }
        });
        c = chooser();
        need(c != null, "so does a click on the picture");
        final JFileChooser shut = c;
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                shut.cancelSelection();
            }
        });
        need(drawing("s").name.equals("a.svg"), "Cancel keeps the drawing");
        need(swing(new Callable<Boolean>() {

            public Boolean call() {
                return d.e.duplicate("s").drawing == d.e.graph().node("s").drawing && NodeCanvasCheck.find(d.c.menu("pen", null).getComponents(), "Choose SVG") == null;
            }
        }), "a duplicate has the drawing; other nodes have no such entry");
        AlcStageLock.set(true);
        need(drop(title("s"), b) && says("b.svg: 1 shape"), "with Stage Lock on it still works");
        AlcStageLock.set(false);

        // a full brush, and a big drawing on the screen
        BufferedImage im = new BufferedImage(1100, 700, BufferedImage.TYPE_INT_RGB);
        StringBuilder big = new StringBuilder(SVG);
        for (int i = 0; i < 500; i++) {
            big.append("<path fill='#").append(100 + i).append("' d='M").append(i % 25 * 10).append(' ').append(i / 25 * 10);
            for (int k = 0; k < 36; k++) {
                big.append('L').append(i % 25 * 10 + k % 7).append(' ').append(i / 25 * 10 + k * 5 % 9);
            }
            big.append("Z'/>");
        }
        double plain = frame(im);   // small, big, small, big...: one busy moment of the computer can't decide it
        need(drop(title("s"), file(dir, "big.svg", big + "</svg>")) && says("big.svg: 500 shapes"), "a big drawing: " + said());
        double with = frame(im);
        for (int i = 0; i < 4; i++) {
            drop(title("s"), b);
            says("b.svg: 1 shape");
            plain = Math.min(plain, frame(im));
            drop(title("s"), new File(dir, "big.svg"));
            says("big.svg: 500 shapes");
            with = Math.min(with, frame(im));
        }
        need(with < plain + 2, String.format(java.util.Locale.ROOT, "doesn't slow the canvas: %.1f ms a frame, %.1f with a small one", with, plain));

        // a real drag from another place on the screen
        open();
        final JFrame f = new JFrame();
        final JLabel from = new JLabel("a.svg");
        from.setTransferHandler(new TransferHandler() {

            @Override
            public int getSourceActions(JComponent c) {
                return COPY;
            }

            @Override
            protected Transferable createTransferable(JComponent c) {
                return new Files(a);
            }
        });
        from.addMouseMotionListener(new MouseAdapter() {

            boolean gone;

            @Override
            public void mouseDragged(MouseEvent e) {
                if (!gone) {
                    gone = true;
                    from.getTransferHandler().exportAsDrag(from, e, TransferHandler.COPY);
                }
            }
        });
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                f.setUndecorated(true);
                f.add(from, "North");
                d.c.setPreferredSize(new java.awt.Dimension(1100, 700));
                f.add(d.c);
                f.pack();
                f.setVisible(true);
            }
        });
        Robot r = new Robot();
        r.setAutoDelay(30);
        r.waitForIdle();
        Point s = from.getLocationOnScreen(), z = d.c.getLocationOnScreen(), to = title("s");
        r.mouseMove(s.x + 10, s.y + 8);
        r.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        for (int i = 1; i <= 12; i++) {
            r.mouseMove(s.x + 10 + (z.x + to.x - s.x - 10) * i / 12, s.y + 8 + (z.y + to.y - s.y - 8) * i / 12);
        }
        r.mouseMove(z.x + to.x + 1, z.y + to.y);
        Thread.sleep(200);
        need("s".equals(d.c.lit()), "a file dragged over the node lights it up");
        r.mouseMove(z.x + 1000, z.y + 650);
        Thread.sleep(200);
        need(d.c.lit() == null, "and away from it, not");
        r.mouseMove(z.x + to.x, z.y + to.y);
        Thread.sleep(200);
        r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        need(says("a.svg: 3 shapes") && drawing("s") != null && d.c.lit() == null, "and let go, it is used");
        for (File q : dir.listFiles()) {
            q.delete();
        }
        dir.delete();
    }

    /** the middle time of painting the canvas, in ms */
    static double frame(BufferedImage im) {
        double[] t = new double[41];
        for (int i = 0; i < t.length; i++) {
            long a = System.nanoTime();
            d.c.paint(im.getGraphics());
            t[i] = (System.nanoTime() - a) / 1e6;
        }
        Arrays.sort(t);
        return t[20];
    }

    static String aloud() throws Exception {
        return swing(new Callable<String>() {

            public String call() {
                d.c.setSelected("s");
                return d.c.getAccessibleContext().getAccessibleName();
            }
        });
    }

    static void pick(final JFileChooser c, final File f) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                c.setSelectedFile(f);
                c.approveSelection();
            }
        });
    }

    /** the slow file arrives */
    static void feed(File pipe) throws Exception {
        FileOutputStream o = new FileOutputStream(pipe);
        o.write((SVG + RED + "</svg>").getBytes("UTF-8"));
        o.close();
        Thread.sleep(300);
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
            }
        });
    }
}
