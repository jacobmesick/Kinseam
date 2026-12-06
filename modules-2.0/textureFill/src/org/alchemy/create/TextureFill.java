package org.alchemy.create;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Paint;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.prefs.Preferences;
import javax.imageio.ImageIO;
import javax.swing.JComboBox;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import org.alchemy.core.AlcClockTimer;
import org.alchemy.core.AlcConstants;
import org.alchemy.core.AlcFolders;
import org.alchemy.core.AlcLive;
import org.alchemy.core.AlcModule;
import org.alchemy.core.AlcMusic;
import org.alchemy.core.AlcShape;
import org.alchemy.core.AlcStrokeRecorder;
import org.alchemy.core.AlcSubComboBox;
import org.alchemy.core.AlcSubControls;
import org.alchemy.core.AlcSubSlider;
import org.alchemy.core.AlcToolBarSubSection;

public class TextureFill
extends AlcModule
implements AlcConstants {
    private static final int T = 512;
    private static final int MASK = 511;
    private static final int MAX_LIVE = 16;
    private static final String NONE = "(none)";
    private static final String ADD = "Add texture...";
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/textureFill");
    private String opacityName = PREFS.get("opacity", "clouds.png");
    private String colourName = PREFS.get("colour", "seams.png");
    private int scale = PREFS.getInt("scale", 100);                  // opacity texture size
    private int colourScale = PREFS.getInt("colourScale", scale);    // colour texture size
    private boolean invertOpacity = PREFS.getBoolean("invertOpacity", false);
    private boolean invertColour = PREFS.getBoolean("invertColour", false);
    private int strength = PREFS.getInt("strength", 100);          // how much the opacity texture shows
    private boolean gradient = PREFS.getBoolean("gradient", true);  // colour texture blends your two colours
    private int size = PREFS.getInt("size", 80);
    private int bounce = PREFS.getInt("bounce", 50);
    private int jump = PREFS.getInt("jump", 40);
    private int glow = PREFS.getInt("glow", 70);
    private int highlight = PREFS.getInt("highlight", 25);
    private int darken = PREFS.getInt("darken", 50);
    private int drift = PREFS.getInt("drift", 20);
    private static final Map<String, int[]> CACHE = new HashMap<String, int[]>();
    private int[] opacityTex;
    private int[] colourTex;
    private final List<Fill> fills = new ArrayList<Fill>();
    private final Map<Long, Tile> tiles = new HashMap<Long, Tile>();
    private final int[] alphaLut = new int[256];
    private final int[] rLut = new int[256];
    private final int[] gLut = new int[256];
    private final int[] bLut = new int[256];
    private final AlcStrokeRecorder recorder = new AlcStrokeRecorder(2.0f);
    private final AlcMusic music = new AlcMusic((AlcModule)this).ownMotion();
    private final Random random = new Random();
    private float colourX;
    private float colourY;
    private float bounceNow = 1.0f;
    private long lastFrame;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubComboBox opacityBox;
    private AlcSubComboBox colourBox;
    private final List<String> boxFiles = new ArrayList<String>();
    private boolean fillingBoxes;
    private AlcClockTimer timer;
    private float envelope;
    private float colourWobble;

    protected void setup() {
        this.loadTextures();
        this.createSubToolBarSection();
        toolBar.addSubToolBarSection(this.subToolBarSection);
        audio.use();
        AlcLive.get().addListener(new AlcLive.Listener(){

            public void freeze() {
                for (Fill fill : TextureFill.this.fills) {
                    TextureFill.this.bake(fill);
                }
                TextureFill.this.fills.clear();
                TextureFill.this.tiles.clear();
            }
        });
        this.lastFrame = System.currentTimeMillis();
        this.timer = new AlcClockTimer(33, new ActionListener(){

            @Override
            public void actionPerformed(ActionEvent actionEvent) {
                try {
                    TextureFill.this.animate();
                }
                catch (Throwable throwable) {
                    // empty catch block
                }
            }
        });
        this.timer.start();
    }

    protected void reselect() {
        this.fillBoxes();
        toolBar.addSubToolBarSection(this.subToolBarSection);
    }

    protected void cleared() {
        this.fills.clear();
        this.tiles.clear();
    }

    static File folder() {
        File file = new File("textures" + File.separator + "fill");
        if (!file.exists()) {
            file.mkdirs();
        }
        return file;
    }

    private static List<String> textureFiles() {
        ArrayList<String> arrayList = new ArrayList<String>();
        File[] fileArray = TextureFill.folder().listFiles();
        if (fileArray != null) {
            for (File file : fileArray) {
                String string = file.getName().toLowerCase();
                if (!file.isFile() || string.startsWith(".") || !string.endsWith(".png") && !string.endsWith(".jpg") && !string.endsWith(".jpeg") && !string.endsWith(".gif") && !string.endsWith(".bmp")) continue;
                arrayList.add(file.getName());
            }
        }
        Collections.sort(arrayList, String.CASE_INSENSITIVE_ORDER);
        return arrayList;
    }

        private static int[] load(String name) {
        if (name == null || name.length() == 0 || NONE.equals(name)) {
            return null;
        }
        synchronized (CACHE) {
            int[] cached = CACHE.get(name);
            if (cached != null) {
                return cached;
            }
        }
        try {
            BufferedImage read = ImageIO.read(new File(TextureFill.folder(), name));
            if (read == null) {
                return null;
            }
            BufferedImage img = new BufferedImage(T, T, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(read, 0, 0, T, T, null);
            g.dispose();
            int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
            int[] grey = new int[T * T];
            for (int k = 0; k < grey.length; ++k) {
                int n = px[k];
                grey[k] = (n >> 16 & 0xFF) * 77 + (n >> 8 & 0xFF) * 150 + (n & 0xFF) * 29 >> 8;
            }
            synchronized (CACHE) {
                CACHE.put(name, grey);
            }
            return grey;
        } catch (Exception e) {
            System.err.println("Texture Fill: could not read " + name + " - " + e);
            return null;
        }
    }

    private void loadTextures() {
        List<String> list = TextureFill.textureFiles();
        if (!NONE.equals(this.opacityName) && !list.contains(this.opacityName)) {
            this.opacityName = list.contains("clouds.png") ? "clouds.png" : (list.isEmpty() ? NONE : list.get(0));
        }
        if (!NONE.equals(this.colourName) && !list.contains(this.colourName)) {
            this.colourName = list.contains("seams.png") ? "seams.png" : NONE;
        }
        this.opacityTex = TextureFill.load(this.opacityName);
        this.colourTex = TextureFill.load(this.colourName);
    }

    private static String label(String string) {
        int n = string.lastIndexOf(46);
        String string2 = (n > 0 ? string.substring(0, n) : string).replace('-', ' ').replace('_', ' ');
        return string2.length() > 0 ? Character.toUpperCase(string2.charAt(0)) + string2.substring(1) : string2;
    }

        private void fillBoxes() {
        if (this.opacityBox == null) {
            return;
        }
        this.fillingBoxes = true;
        try {
            this.boxFiles.clear();
            this.boxFiles.addAll(TextureFill.textureFiles());
            JComboBox jComboBox = this.opacityBox.getComboBox();
            JComboBox jComboBox2 = this.colourBox.getComboBox();
            jComboBox.removeAllItems();
            jComboBox2.removeAllItems();
            jComboBox.addItem(NONE);
            jComboBox2.addItem(NONE);
            for (String string : this.boxFiles) {
                jComboBox.addItem(TextureFill.label(string));
                jComboBox2.addItem(TextureFill.label(string));
            }
            jComboBox.addItem(ADD);
            jComboBox2.addItem(ADD);
            int n = this.boxFiles.indexOf(this.opacityName);
            jComboBox.setSelectedIndex(n >= 0 ? n + 1 : 0);
            int n2 = this.boxFiles.indexOf(this.colourName);
            jComboBox2.setSelectedIndex(n2 >= 0 ? n2 + 1 : 0);
        }
        finally {
            this.fillingBoxes = false;
        }
    }

        private String addTexture(Component component) {
        File[] fileArray = AlcFolders.pick((String)"Add Fill Textures", (String)"fillTextures", (File)TextureFill.folder(), (String)"Images (PNG, JPG)", (String[])new String[]{"png", "jpg", "jpeg", "gif", "bmp"}, (boolean)true, (Component)component);
        if (fileArray.length == 0) {
            return null;
        }
        AlcFolders.copyInto((File[])fileArray, (File)TextureFill.folder());
        String string = fileArray[fileArray.length - 1].getName();
        Map<String, int[]> map = CACHE;
        synchronized (map) {
            CACHE.remove(string);
        }
        return string;
    }

    private void pickFrom(AlcSubComboBox alcSubComboBox, boolean bl) {
        String string;
        if (this.fillingBoxes || alcSubComboBox.getSelectedIndex() < 0) {
            return;
        }
        int n = alcSubComboBox.getSelectedIndex() - 1;   // both lists start with (none)
        if (n == this.boxFiles.size()) {
            string = this.addTexture((Component)alcSubComboBox);
            if (string == null) {
                this.fillBoxes();
                return;
            }
        } else {
            string = n < 0 ? NONE : this.boxFiles.get(n);
        }
        if (bl) {
            this.colourName = string;
            this.colourTex = TextureFill.load(string);
            PREFS.put("colour", string);
        } else {
            this.opacityName = string;
            this.opacityTex = TextureFill.load(string);
            PREFS.put("opacity", string);
        }
        this.fillBoxes();
        this.redrawAll();
    }

    private AlcSubSlider slider(String string, String string2, int n, int n2, int n3, final String string3, final Store store) {
        return AlcSubControls.slider((String)string, (String)string2, (int)n, (int)n2, (int)n3, (AlcSubControls.Setter)new AlcSubControls.Setter(){

            public void set(int n) {
                store.set(n);
                PREFS.putInt(string3, n);
                TextureFill.this.redrawAll();
            }
        });
    }

    private void createSubToolBarSection() {
        this.subToolBarSection = new AlcToolBarSubSection((AlcModule)this);
        this.opacityBox = new AlcSubComboBox("Opacity");
        this.opacityBox.setToolTipText("Opacity texture: white shows your colour, black lets the canvas through");
        this.colourBox = new AlcSubComboBox("Colour");
        this.colourBox.setToolTipText("Colour texture: its white areas light up with the music");
        this.fillBoxes();
        this.opacityBox.addActionListener(new ActionListener(){

            @Override
            public void actionPerformed(ActionEvent actionEvent) {
                TextureFill.this.pickFrom(TextureFill.this.opacityBox, false);
            }
        });
        this.colourBox.addActionListener(new ActionListener(){

            @Override
            public void actionPerformed(ActionEvent actionEvent) {
                TextureFill.this.pickFrom(TextureFill.this.colourBox, true);
            }
        });
        PopupMenuListener popupMenuListener = new PopupMenuListener(){

            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent popupMenuEvent) {
                if (TextureFill.textureFiles().size() != TextureFill.this.boxFiles.size()) {
                    TextureFill.this.fillBoxes();
                }
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent popupMenuEvent) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent popupMenuEvent) {
            }
        };
        this.opacityBox.getComboBox().addPopupMenuListener(popupMenuListener);
        this.colourBox.getComboBox().addPopupMenuListener(popupMenuListener);
        this.subToolBarSection.add((Component)this.opacityBox);
        this.subToolBarSection.add((Component)this.colourBox);
        this.subToolBarSection.add(AlcSubControls.toggle("Invert Opacity", "Swap the opacity texture's black and white", invertOpacity, new AlcSubControls.Setter() {

            public void set(int v) {
                invertOpacity = v == 1;
                PREFS.putBoolean("invertOpacity", invertOpacity);
                redrawAll();
            }
        }));
        this.subToolBarSection.add(AlcSubControls.toggle("Invert Colour", "Swap the colour texture's black and white", invertColour, new AlcSubControls.Setter() {

            public void set(int v) {
                invertColour = v == 1;
                PREFS.putBoolean("invertColour", invertColour);
                redrawAll();
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Opacity Strength", "How much the opacity texture shows: 100% full texture, 0% solid fill", 0, 100, this.strength, "strength", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.strength = n;
            }
        }));
        this.subToolBarSection.add(AlcSubControls.toggle("Gradient", "The colour texture blends from your colour (black areas) to the second colour (white areas) - W swaps them", gradient, new AlcSubControls.Setter() {

            public void set(int v) {
                gradient = v == 1;
                PREFS.putBoolean("gradient", gradient);
                redrawAll();
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Opacity Scale", "Size of the opacity texture on the canvas, % of 512 px", 10, 400, this.scale, "scale", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.scale = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Colour Scale", "Size of the colour texture on the canvas, % of 512 px", 10, 400, this.colourScale, "colourScale", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.colourScale = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Size", "Width of a band (a stroke that does not close) and of a click", 4, 600, this.size, "size", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.size = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Bounce", "How much the textures grow on each hit", 0, 100, this.bounce, "bounce", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.bounce = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Jump", "How far the textures hop to a new place on each hit", 0, 100, this.jump, "jump", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.jump = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Glow", "How bright the colour texture flashes on each hit", 0, 100, this.glow, "glow", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.glow = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Highlight", "How bright the colour texture stays between hits", 0, 100, this.highlight, "highlight", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.highlight = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Darken", "How far the opacity texture sinks between hits (it lifts on each hit)", 0, 100, this.darken, "darken", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.darken = n;
            }
        }));
        this.subToolBarSection.add((Component)this.slider("Drift", "How fast the colour texture slides across the fill", 0, 100, this.drift, "drift", new Store(){

            @Override
            public void set(int n) {
                TextureFill.this.drift = n;
            }
        }));
        this.music.addTo(this.subToolBarSection);
    }

    public void mousePressed(MouseEvent mouseEvent) {
        this.recorder.press(mouseEvent);
    }

    public void mouseDragged(MouseEvent mouseEvent) {
        this.recorder.drag(mouseEvent);
    }

    public void mouseReleased(MouseEvent mouseEvent) {
        List<Point2D.Float> list = this.recorder.release(mouseEvent);
        GeneralPath generalPath = this.outline(list);
        if (generalPath == null) {
            return;
        }
        Color color = canvas.getColor();
        AlcShape alcShape = new AlcShape(generalPath);
        alcShape.setStyle(2);
        alcShape.setColor(color);
        alcShape.setAlpha(canvas.getAlpha());
        Fill fill = new Fill();
        fill.shape = alcShape;
        Rectangle2D rectangle2D = generalPath.getBounds2D();
        fill.cx = (float)rectangle2D.getCenterX();
        fill.cy = (float)rectangle2D.getCenterY();
        fill.key = canvas.getAlpha() << 24 | color.getRGB() & 0xFFFFFF;
        fill.end = canvas.getSecondColor().getRGB() & 0xFFFFFF;
        fill.hasEnd = true;
        this.fills.add(fill);
        while (this.fills.size() > 16) {
            this.bake(this.fills.remove(0));
        }
        this.render();
        TextureFill.canvas.shapes.add(alcShape);
        canvas.requestRedraw();
    }

    private GeneralPath outline(List<Point2D.Float> list) {
        int n;
        if (list == null || list.isEmpty()) {
            return null;
        }
        float f = 0.0f;
        for (int i = 1; i < list.size(); ++i) {
            f += (float)list.get(i).distance(list.get(i - 1));
        }
        GeneralPath generalPath = new GeneralPath(1);
        if (f < 6.0f) {
            Point2D.Float float_ = list.get(0);
            float f2 = (float)this.size / 2.0f;
            generalPath.append(new Ellipse2D.Float(float_.x - f2, float_.y - f2, f2 * 2.0f, f2 * 2.0f), false);
            return generalPath;
        }
        float f3 = (float)list.get(0).distance(list.get(list.size() - 1));
        if (f3 < Math.max(40.0f, f * 0.2f)) {
            List<Point2D.Float> list2 = AlcStrokeRecorder.resample(list, 3.0f);
            for (int i = 0; i < list2.size(); ++i) {
                Point2D.Float float_ = (Point2D.Float)list2.get(i);
                if (i == 0) {
                    generalPath.moveTo(float_.x, float_.y);
                    continue;
                }
                generalPath.lineTo(float_.x, float_.y);
            }
            generalPath.closePath();
            return generalPath;
        }
        List<Point2D.Float> list3 = AlcStrokeRecorder.resample(list, (float)Math.max(3.0f, (float)this.size / 8.0f));
        int n2 = list3.size();
        if (n2 < 2) {
            return null;
        }
        float f4 = (float)this.size / 2.0f;
        float[] fArray = new float[n2];
        float[] fArray2 = new float[n2];
        for (n = 0; n < n2; ++n) {
            Point2D.Float float_ = (Point2D.Float)list3.get(Math.max(0, n - 1));
            Point2D.Float float_2 = (Point2D.Float)list3.get(Math.min(n2 - 1, n + 1));
            float f5 = float_2.x - float_.x;
            float f6 = float_2.y - float_.y;
            float f7 = (float)Math.sqrt(f5 * f5 + f6 * f6);
            if (f7 < 0.001f) {
                f7 = 1.0f;
                f5 = 1.0f;
            }
            fArray[n] = -f6 / f7;
            fArray2[n] = f5 / f7;
        }
        generalPath.moveTo(((Point2D.Float)list3.get((int)0)).x + fArray[0] * f4, ((Point2D.Float)list3.get((int)0)).y + fArray2[0] * f4);
        for (n = 1; n < n2; ++n) {
            generalPath.lineTo(((Point2D.Float)list3.get((int)n)).x + fArray[n] * f4, ((Point2D.Float)list3.get((int)n)).y + fArray2[n] * f4);
        }
        TextureFill.cap(generalPath, (Point2D.Float)list3.get(n2 - 1), fArray[n2 - 1], fArray2[n2 - 1], f4);
        for (n = n2 - 1; n >= 0; --n) {
            generalPath.lineTo(((Point2D.Float)list3.get((int)n)).x - fArray[n] * f4, ((Point2D.Float)list3.get((int)n)).y - fArray2[n] * f4);
        }
        TextureFill.cap(generalPath, (Point2D.Float)list3.get(0), -fArray[0], -fArray2[0], f4);
        generalPath.closePath();
        return generalPath;
    }

    private static void cap(GeneralPath generalPath, Point2D.Float float_, float f, float f2, float f3) {
        for (int i = 1; i < 8; ++i) {
            double d = Math.PI * (double)i / 8.0;
            float f4 = (float)Math.cos(d);
            float f5 = (float)Math.sin(d);
            generalPath.lineTo(float_.x + (f * f4 + f2 * f5) * f3, float_.y + (-f * f5 + f2 * f4) * f3);
        }
    }

    private void animate() {
        long l = System.currentTimeMillis();
        float f = Math.min(0.1f, (float)(l - this.lastFrame) / 1000.0f);
        this.lastFrame = l;
        boolean bl = this.music.kick();
        if (this.fills.isEmpty()) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> identityHashMap = AlcStrokeRecorder.onCanvas();
        Iterator<Fill> iterator = this.fills.iterator();
        while (iterator.hasNext()) {
            if (identityHashMap.containsKey(iterator.next().shape)) continue;
            iterator.remove();
        }
        if (this.fills.isEmpty()) {
            this.tiles.clear();
            return;
        }
        float f2 = this.music.amount();
        this.envelope = f2 * Math.min(1.0f, Math.max(this.music.kickPulse(), this.music.drive() * 0.7f));
        this.bounceNow = 1.0f + (float)this.bounce / 100.0f * 0.6f * f2 * this.music.drive() * ((float)this.music.getSwell() / 50.0f);
        float f3 = (float)(512 * this.scale) / 100.0f;
        float f4 = f3 * 0.5f * ((float)this.jump / 100.0f);
        for (Fill fill : this.fills) {
            if (bl && this.jump > 0) {
                fill.tx = (this.random.nextFloat() * 2.0f - 1.0f) * f4;
                fill.ty = (this.random.nextFloat() * 2.0f - 1.0f) * f4;
            }
            float f5 = Math.min(1.0f, f * 18.0f);
            fill.jx += (fill.tx - fill.jx) * f5;
            fill.jy += (fill.ty - fill.jy) * f5;
        }
        float f6 = (float)this.drift / 100.0f * 60.0f * f;
        float f7 = this.music.wobble() * 40.0f * ((float)this.music.getRipple() / 50.0f);
        this.colourX += f6;
        this.colourY += f6 * 0.37f;
        this.colourWobble = f7;
        this.render();
        canvas.requestRedraw();
    }

    private void redrawAll() {
        if (!this.fills.isEmpty()) {
            this.render();
            canvas.requestRedraw();
        }
    }

        /** The tile repeats every q periods of the larger texture and p of the smaller, so both
     *  sizes can be set separately and the fill still tiles without seams */
    private int tileQ = 1, opStep = 1, colStep = 1;
    private float tileSize = T;

    private void tiling() {
        float so = T * scale / 100f, sc = T * colourScale / 100f;
        float big = Math.max(so, sc), small = Math.min(so, sc);
        float r = big / small;
        int bestQ = 1, bestP = Math.max(1, Math.round(r));
        float bestErr = Math.abs(bestP - r) / r;
        for (int q = 2; q <= 4; q++) {
            int pp = Math.max(1, Math.round(r * q));
            float err = Math.abs((float) pp / q - r) / r;
            if (err < bestErr - 0.01f) {
                bestErr = err;
                bestQ = q;
                bestP = pp;
            }
        }
        tileQ = bestQ;
        tileSize = bestQ * big;
        if (so >= sc) {
            opStep = bestQ;
            colStep = bestP;
        } else {
            colStep = bestQ;
            opStep = bestP;
        }
    }

    private static final int NO_END = -1;

    private long tileKey(Fill fill) {
        int end = gradient && fill.hasEnd ? fill.end : NO_END;
        return ((long) end << 32) | (fill.key & 0xFFFFFFFFL);
    }

    private void render() {
        tiling();
        float f = (float)this.darken / 100.0f;
        float f2 = 1.0f - this.envelope;
        float f3 = 1.0f + 2.5f * f * f2;
        float f4 = 1.0f - 0.6f * f * f2;
        float f5 = (float)this.highlight / 100.0f * 0.6f + (float)this.glow / 100.0f * 1.4f * this.envelope;
        float amount = strength / 100f;
        HashSet<Long> keys = new HashSet<Long>();
        for (Fill fill : this.fills) {
            keys.add(tileKey(fill));
        }
        this.tiles.keySet().retainAll(keys);
        int n = (int)Math.floor(this.colourX + this.colourWobble);
        int n2 = (int)Math.floor(this.colourY + this.colourWobble * 0.6f);
        int[] op = this.opacityTex;
        int[] col = this.colourTex;
        boolean invO = invertOpacity && op != null, invC = invertColour;
        for (Long lk : keys) {
            Tile tile = this.tiles.get(lk);
            if (tile == null) {
                tile = new Tile();
                this.tiles.put(lk, tile);
            }
            int key = (int) (lk & 0xFFFFFFFFL);
            int endRgb = (int) (lk >>> 32);
            boolean grad = endRgb != NO_END && col != null;
            int n3 = key >>> 24 & 0xFF;
            int n4 = key >> 16 & 0xFF;
            int n5 = key >> 8 & 0xFF;
            int n6 = key & 0xFF;
            int e4 = endRgb >> 16 & 0xFF, e5 = endRgb >> 8 & 0xFF, e6 = endRgb & 0xFF;
            for (int i = 0; i < 256; ++i) {
                // Opacity Strength: 0% pulls every pixel to solid, 100% is the texture as it is
                int vi = 255 - Math.round((255 - i) * amount);
                double d = Math.pow((double)vi / 255.0, f3) * (double)f4;
                this.alphaLut[i] = (int)Math.round(Math.min(1.0, d) * n3);
                int c = invC ? 255 - i : i;
                float t = c / 255f;
                int br = n4, bg = n5, bb = n6;
                if (grad) {
                    // black areas: your colour, white areas: the second colour
                    br = Math.round(n4 + (e4 - n4) * t);
                    bg = Math.round(n5 + (e5 - n5) * t);
                    bb = Math.round(n6 + (e6 - n6) * t);
                }
                float f6 = Math.min(1.0f, t * f5);
                this.rLut[i] = br + Math.round((float)(255 - br) * f6);
                this.gLut[i] = bg + Math.round((float)(255 - bg) * f6);
                this.bLut[i] = bb + Math.round((float)(255 - bb) * f6);
            }
            if (col == null) {
                // no colour texture: invert has nothing to swap, the fill stays your colour
                this.rLut[0] = n4;
                this.gLut[0] = n5;
                this.bLut[0] = n6;
            }
            BufferedImage bufferedImage = tile.img[1 - tile.front];
            int[] out = ((DataBufferInt)bufferedImage.getRaster().getDataBuffer()).getData();
            for (int i = 0; i < T; ++i) {
                int row = i * T;
                int opRow = (i * opStep & MASK) * T;
                int colRow = (i * colStep + n2 & MASK) * T;
                for (int j = 0; j < T; ++j) {
                    int v = op == null ? 255 : op[opRow + (j * opStep & MASK)];
                    if (invO) {
                        v = 255 - v;
                    }
                    int c = col == null ? 0 : col[colRow + (j * colStep + n & MASK)];
                    out[row + j] = this.alphaLut[v] << 24 | this.rLut[c] << 16 | this.gLut[c] << 8 | this.bLut[c];
                }
            }
            tile.front = 1 - tile.front;
        }
        float f7 = tileSize * this.bounceNow;
        for (Fill fill : this.fills) {
            Tile tile = this.tiles.get(tileKey(fill));
            if (tile == null) continue;
            Rectangle2D.Float float_ = new Rectangle2D.Float(fill.cx + fill.jx - f7 / 2.0f, fill.cy + fill.jy - f7 / 2.0f, f7, f7);
            fill.shape.setTexturePaint((Paint)new TexturePaint(tile.img[tile.front], float_));
        }
    }

    private void bake(Fill fill) {
        Paint paint = fill.shape.getTexturePaint();
        if (!(paint instanceof TexturePaint)) {
            return;
        }
        TexturePaint texturePaint = (TexturePaint)paint;
        BufferedImage bufferedImage = texturePaint.getImage();
        BufferedImage bufferedImage2 = new BufferedImage(bufferedImage.getWidth(), bufferedImage.getHeight(), 2);
        int[] nArray = ((DataBufferInt)bufferedImage.getRaster().getDataBuffer()).getData();
        int[] nArray2 = ((DataBufferInt)bufferedImage2.getRaster().getDataBuffer()).getData();
        System.arraycopy(nArray, 0, nArray2, 0, nArray.length);
        fill.shape.setTexturePaint((Paint)new TexturePaint(bufferedImage2, texturePaint.getAnchorRect()));
    }

    private static final class Fill {
        AlcShape shape;
        float cx;
        float cy;
        float jx;
        float jy;
        float tx;
        float ty;
        int key;
        int end;          // the second colour when it was drawn (gradient)
        boolean hasEnd;   // false for fills saved before gradients

        private Fill() {
        }
    }

    private static interface Store {
        public void set(int var1);
    }

    private static final class Tile {
        final BufferedImage[] img = new BufferedImage[]{new BufferedImage(512, 512, 2), new BufferedImage(512, 512, 2)};
        int front;

        private Tile() {
        }
    }
}
