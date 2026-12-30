package org.alchemy.create;

import org.alchemy.core.AlcTime;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Paint;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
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
import org.alchemy.core.AlcFillTexture;
import org.alchemy.core.AlcLive;
import org.alchemy.core.AlcModule;
import org.alchemy.core.AlcMusic;
import org.alchemy.core.AlcShape;
import org.alchemy.core.AlcUndone;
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
    private static final Map<String, AlcFillTexture> CACHE = new HashMap<String, AlcFillTexture>();
    private static boolean fitRepeats = PREFS.getBoolean("fitRepeats", true);
    private static boolean blendSeams = PREFS.getBoolean("blendSeams", true);
    private AlcFillTexture opacityTex;
    private AlcFillTexture colourTex;
    private final List<Fill> fills = new ArrayList<Fill>();
    /** undone or cleared strokes: an Undo or a Redo brings every one back moving */
    private final AlcUndone<Fill> undone = new AlcUndone<Fill>() {

        @Override
        protected AlcShape anchor(Fill f) {
            return f.shape;
        }
    };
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
    private TextureGrid opacityGrid, colourGrid;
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
                undone.clear();
                TextureFill.this.tiles.clear();
            }
        });
        this.lastFrame = AlcTime.ms();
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
        undone.cleared(fills);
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

    private static AlcFillTexture load(String name) {
        if (name == null || name.length() == 0 || NONE.equals(name)) {
            return null;
        }
        String key = name + "|" + fitRepeats + "|" + blendSeams;
        synchronized (CACHE) {
            AlcFillTexture cached = CACHE.get(key);
            if (cached != null) {
                return cached;
            }
        }
        try {
            AlcFillTexture t = AlcFillTexture.read(new File(TextureFill.folder(), name), fitRepeats, blendSeams);
            if (t == null) {
                return null;
            }
            if (t.note.length() > 0) {
                System.out.println("Texture Fill: " + name + " -" + " " + t.note);
            }
            synchronized (CACHE) {
                CACHE.put(key, t);
            }
            return t;
        } catch (Exception e) {
            System.err.println("Texture Fill: could not read " + name + " - " + e);
            return null;
        }
    }

    private void reloadTextures() {
        this.opacityTex = TextureFill.load(this.opacityName);
        this.colourTex = TextureFill.load(this.colourName);
        this.redrawAll();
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

    static String labelOf(String string) {
        return label(string);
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
        if (this.opacityGrid != null) {
            this.opacityGrid.revalidate();
            this.opacityGrid.repaint();
            this.colourGrid.revalidate();
            this.colourGrid.repaint();
        }
    }

        private String addTexture(Component component) {
        File[] fileArray = AlcFolders.pick((String)"Add Fill Textures", (String)"fillTextures", (File)TextureFill.folder(), (String)"Images (PNG, JPG)", (String[])new String[]{"png", "jpg", "jpeg", "gif", "bmp"}, (boolean)true, (Component)component);
        if (fileArray.length == 0) {
            return null;
        }
        AlcFolders.copyInto((File[])fileArray, (File)TextureFill.folder());
        String string = fileArray[fileArray.length - 1].getName();
        for (File f : fileArray) {
            TextureGrid.forget(f.getName());
        }
        synchronized (CACHE) {
            CACHE.keySet().removeIf(k -> k.startsWith(string + "|"));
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
        // Kinseam: pictures instead of lists - the lists stay (hidden) for MIDI, songs, presets and undo
        this.opacityGrid = new TextureGrid("Opacity", this.opacityBox, this.boxFiles, TextureFill.folder());
        this.colourGrid = new TextureGrid("Colour", this.colourBox, this.boxFiles, TextureFill.folder());
        MouseAdapter refresh = new MouseAdapter() {

            @Override
            public void mouseEntered(MouseEvent e) {
                // files added to the folder outside Kinseam show up
                if (TextureFill.textureFiles().size() != TextureFill.this.boxFiles.size()) {
                    TextureFill.this.fillBoxes();
                }
            }
        };
        this.opacityGrid.addMouseListener(refresh);
        this.colourGrid.addMouseListener(refresh);
        this.opacityBox.setVisible(false);
        this.colourBox.setVisible(false);
        this.subToolBarSection.add((Component)this.opacityBox);
        this.subToolBarSection.add((Component)this.colourBox);
        this.subToolBarSection.add((Component)this.opacityGrid);
        this.subToolBarSection.add((Component)this.colourGrid);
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
        this.subToolBarSection.add(AlcSubControls.toggle("Fit Repeats", "A pattern that repeats is cut to a whole number of repeats, so the copies line up", fitRepeats, new AlcSubControls.Setter() {

            public void set(int v) {
                fitRepeats = v == 1;
                PREFS.putBoolean("fitRepeats", fitRepeats);
                reloadTextures();
            }
        }));
        this.subToolBarSection.add(AlcSubControls.toggle("Blend Seams", "Where an image's edges don't match, they are blended so the joins don't show", blendSeams, new AlcSubControls.Setter() {

            public void set(int v) {
                blendSeams = v == 1;
                PREFS.putBoolean("blendSeams", blendSeams);
                reloadTextures();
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
        // Kinseam: the shape as drawn - its own outline, straight between the points
        float lw = Math.max(1f, canvas.getLineWidth());
        if (f < 3.0f) {
            // a tap: a dot the size of the line weight
            Point2D.Float p0 = list.get(0);
            generalPath.append(new Ellipse2D.Float(p0.x - lw / 2f, p0.y - lw / 2f, lw, lw), false);
            return generalPath;
        }
        List<Point2D.Float> pts = AlcStrokeRecorder.resample(list, 1.5f);
        if (pts.size() < 2) {
            pts = list;
        }
        double area = 0;
        for (int i = 0; i < pts.size(); i++) {
            Point2D.Float a = pts.get(i), b = pts.get((i + 1) % pts.size());
            area += a.x * b.y - b.x * a.y;
        }
        area = Math.abs(area) / 2;
        // a closed shape with real inside: fill it
        if (area > Math.max(12.0, f * 0.6)) {
            for (int i = 0; i < pts.size(); ++i) {
                Point2D.Float p = pts.get(i);
                if (i == 0) {
                    generalPath.moveTo(p.x, p.y);
                } else {
                    generalPath.lineTo(p.x, p.y);
                }
            }
            generalPath.closePath();
            return generalPath;
        }
        // (almost) no inside - a straight line or a scribble back and forth: a line of the line weight
        float half = lw / 2f;
        List<Point2D.Float> list3 = pts;
        int n2 = list3.size();
        float[] fArray = new float[n2];
        float[] fArray2 = new float[n2];
        for (n = 0; n < n2; ++n) {
            Point2D.Float a = list3.get(Math.max(0, n - 1));
            Point2D.Float b = list3.get(Math.min(n2 - 1, n + 1));
            float dx = b.x - a.x, dy = b.y - a.y;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 0.001f) {
                len = 1.0f;
                dx = 1.0f;
            }
            fArray[n] = -dy / len;
            fArray2[n] = dx / len;
        }
        generalPath.moveTo(list3.get(0).x + fArray[0] * half, list3.get(0).y + fArray2[0] * half);
        for (n = 1; n < n2; ++n) {
            generalPath.lineTo(list3.get(n).x + fArray[n] * half, list3.get(n).y + fArray2[n] * half);
        }
        for (n = n2 - 1; n >= 0; --n) {
            generalPath.lineTo(list3.get(n).x - fArray[n] * half, list3.get(n).y - fArray2[n] * half);
        }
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
        long l = AlcTime.ms();
        float f = Math.min(0.1f, (float)(l - this.lastFrame) / 1000.0f);
        this.lastFrame = l;
        boolean bl = this.music.kick();
        if (undone.none(this.fills)) {
            return;
        }
        IdentityHashMap<AlcShape, Boolean> identityHashMap = AlcStrokeRecorder.onCanvas();
        Iterator<Fill> iterator = this.fills.iterator();
        while (iterator.hasNext()) {
            Fill gone = iterator.next();
            if (identityHashMap.containsKey(gone.shape)) continue;
            undone.keep(gone);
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
        // the tile is drawn at the size it shows on screen (sharp at every size)
        final int R = Math.max(64, Math.min(MAX_TILE, Math.round(tileSize)));
        final AlcFillTexture opT = this.opacityTex, colT = this.colourTex;
        final Axis opX = opT == null ? null : new Axis(R, opStep, 0f), opY = opT == null ? null : new Axis(R, opStep, 0f);
        final Axis colX = colT == null ? null : new Axis(R, colStep, this.colourX + this.colourWobble);
        final Axis colY = colT == null ? null : new Axis(R, colStep, this.colourY + this.colourWobble * 0.6f);
        Object op = opT, col = colT;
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
            tile.size(R);
            BufferedImage bufferedImage = tile.img[1 - tile.front];
            final int[] out = ((DataBufferInt)bufferedImage.getRaster().getDataBuffer()).getData();
            final int[] aL = this.alphaLut.clone(), rL = this.rLut.clone(), gL = this.gLut.clone(), bL = this.bLut.clone();
            final boolean invOp = invO;
            final int[] opLv = opT == null ? null : opT.levels[opX.level];
            final int[] colLv = colT == null ? null : colT.levels[colX.level];
            org.alchemy.core.AlcParallel.forEach(R, new java.util.function.IntConsumer() {

                public void accept(int i) {
                    int row = i * R;
                    for (int j = 0; j < R; ++j) {
                        int v = opLv == null ? 255 : sample(opLv, opX, j, opY, i);
                        if (invOp) {
                            v = 255 - v;
                        }
                        int c = colLv == null ? 0 : sample(colLv, colX, j, colY, i);
                        out[row + j] = aL[v] << 24 | rL[c] << 16 | gL[c] << 8 | bL[c];
                    }
                }
            });
            tile.front = 1 - tile.front;
        }
        float f7 = tileSize * this.bounceNow;
        for (Fill fill : this.fills) {
            Tile tile = this.tiles.get(tileKey(fill));
            if (tile == null) continue;
            float ax = fill.cx + fill.jx - f7 / 2.0f, ay = fill.cy + fill.jy - f7 / 2.0f;
            if (this.bounceNow == 1.0f) {
                ax = Math.round(ax);   // whole pixels: tile pixels land on screen pixels
                ay = Math.round(ay);
            }
            Rectangle2D.Float float_ = new Rectangle2D.Float(ax, ay, f7, f7);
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
        BufferedImage[] img = new BufferedImage[]{new BufferedImage(512, 512, 2), new BufferedImage(512, 512, 2)};
        int front;

        private Tile() {
        }

        void size(int r) {
            if (img[0].getWidth() != r) {
                img = new BufferedImage[]{new BufferedImage(r, r, 2), new BufferedImage(r, r, 2)};
                front = 0;
            }
        }
    }

    /** Biggest tile drawn (px); bigger fills are drawn from it scaled up */
    private static final int MAX_TILE = 1536;

    /**
     * Where each tile pixel (along one axis) reads from a texture: which size of the texture
     * (the smaller copies when shrinking, so nothing is skipped), the two pixels either side
     * and how far between them (0..256).
     */
    private static final class Axis {

        final int level, size;
        final int[] a, b, f;

        Axis(int r, int repeats, float offset) {
            float step = repeats * (float) AlcFillTexture.T / r;   // texture pixels per tile pixel
            int l = 0;
            while (step > 1.5f && (AlcFillTexture.T >> (l + 1)) >= 4) {
                step /= 2f;
                l++;
            }
            level = l;
            size = AlcFillTexture.T >> l;
            a = new int[r];
            b = new int[r];
            f = new int[r];
            float scale = (float) size * repeats / r;
            float off = offset / (1 << l);
            for (int i = 0; i < r; i++) {
                float u = (i + 0.5f) * scale - 0.5f + off;
                int u0 = (int) Math.floor(u);
                a[i] = Math.floorMod(u0, size);
                b[i] = Math.floorMod(u0 + 1, size);
                f[i] = Math.round((u - u0) * 256);
            }
        }
    }

    private static int sample(int[] lv, Axis x, int j, Axis y, int i) {
        int s = x.size;
        int r0 = y.a[i] * s, r1 = y.b[i] * s;
        int fx = x.f[j], fy = y.f[i];
        int xa = x.a[j], xb = x.b[j];
        int top = lv[r0 + xa] * (256 - fx) + lv[r0 + xb] * fx;
        int bot = lv[r1 + xa] * (256 - fx) + lv[r1 + xb] * fx;
        return (top * (256 - fy) + bot * fy + 32768) >> 16;
    }
}
