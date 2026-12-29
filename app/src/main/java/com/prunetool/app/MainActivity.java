package com.prunetool.app;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    private static final int PICK = 1;
    private File root;
    private SoundPool sounds;
    private int click;
    private FrameLayout screen;
    private ProgressBar bar;
    private TextView percentText;
    private boolean busy, onWorld;
    private int[][] pending;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new File(getFilesDir(), "data");
        root.mkdirs();
        sounds = new SoundPool(4, AudioManager.STREAM_MUSIC, 0);
        click = sounds.load(this, R.raw.click, 1);
        if (project().isDirectory()) world(); else home();
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onBackPressed() {
        if (busy) return;
        if (onWorld) home(); else super.onBackPressed();
    }

    private File project() { return new File(root, "world"); }

    private GradientDrawable box(int fill, int edge) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(6, edge);
        d.setCornerRadius(0);
        return d;
    }

    private TextView text(String value, float size) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(Color.WHITE);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setShadowLayer(1, 4, 4, Color.BLACK);
        v.setGravity(Gravity.CENTER);
        v.setPadding(8, 12, 8, 12);
        return v;
    }

    private Button button(String label, int color, final Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setSoundEffectsEnabled(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(17);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setShadowLayer(1, 3, 3, Color.BLACK);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, stone(color, Color.WHITE));
        states.addState(new int[0], stone(color, Color.BLACK));
        b.setBackground(states);
        if (Build.VERSION.SDK_INT >= 21) b.setStateListAnimator(null);
        b.setPadding(24, 30, 24, 36);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sounds.play(click, 1, 1, 1, 0, 1);
                action.run();
            }
        });
        b.setLayoutParams(wide());
        return b;
    }

    private int shade(int c, int by) {
        return Color.rgb(Math.max(0, Math.min(255, Color.red(c) + by)),
                Math.max(0, Math.min(255, Color.green(c) + by)), Math.max(0, Math.min(255, Color.blue(c) + by)));
    }

    /** Square, bevelled block button: outline, light top-left edge, dark bottom edge. */
    private Drawable stone(int color, int outline) {
        LayerDrawable d = new LayerDrawable(new Drawable[] {new ColorDrawable(outline),
                new ColorDrawable(shade(color, 65)), new ColorDrawable(shade(color, -55)), new ColorDrawable(color)});
        d.setLayerInset(1, 6, 6, 6, 6);
        d.setLayerInset(2, 14, 14, 6, 6);
        d.setLayerInset(3, 14, 14, 14, 22);
        return d;
    }

    private LinearLayout.LayoutParams wide() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, 12, 0, 12);
        return p;
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(48, 48, 48, 48);
        return c;
    }

    /** Full-screen background with a scrolling page on top. */
    private void show(View content) {
        screen = new FrameLayout(this);
        ImageView bg = new ImageView(this);
        bg.setImageResource(R.drawable.bg);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        screen.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        View shadeView = new View(this);
        shadeView.setBackgroundColor(onWorld ? 0xB8000000 : 0x30000000);
        screen.addView(shadeView, new FrameLayout.LayoutParams(-1, -1));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        screen.addView(scroll);
        setContentView(screen);
    }

    private void home() {
        onWorld = false;
        LinearLayout page = column();
        LinearLayout[] part = new LinearLayout[4];
        for (int i = 0; i < 4; i++) {
            part[i] = new LinearLayout(this);
            part[i].setOrientation(LinearLayout.VERTICAL);
            part[i].setGravity(i == 3 ? Gravity.BOTTOM : Gravity.CENTER);
            page.addView(part[i], new LinearLayout.LayoutParams(-1, 0, 1));
        }
        LinearLayout name = new LinearLayout(this);
        name.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("Trim PE", 54);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        name.addView(title);
        TextView by = text("by windxio", 17);
        by.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        by.setGravity(Gravity.RIGHT);
        name.addView(by);
        part[0].addView(name, new LinearLayout.LayoutParams(-2, -2));
        part[2].addView(button("Open World", 0xFF727272, new Runnable() {
            public void run() {
                if (project().isDirectory()) { world(); return; }
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i.setType("*/*"), PICK);
            }
        }));
        part[2].addView(button("About", 0xFF727272, new Runnable() {
            public void run() { info("About Trim PE", "Trim PE is a Minecraft Bedrock Edition World Trimmer for Android.\n\nAndroid app developed and owned by WindX.\nUsername: windx.io\nDiscord: windx.io\nGitHub: https://github.com/saifg0391-rgb/Trim-PE\n\nCredits\nBased on MCBE Prune Tool by FoxyNoTail.\n\nLicense\nFree software under the GNU GPL v3. You may use, modify and share it under the same license. No warranty.\n\n\u00a9 WindX (Android app). Original tool \u00a9 FoxyNoTail."); }
        }));
        TextView links = text("Discord: windx.io\nYouTube: wind.xi", 13);
        links.setGravity(Gravity.RIGHT);
        part[3].addView(links, new LinearLayout.LayoutParams(-1, -2));
        show(page);
    }

    private void info(String title, String message) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = column();
        c.setBackgroundColor(0xFF202020);
        c.addView(text(title, 20));
        TextView body = text(message, 16);
        body.setGravity(Gravity.LEFT);
        c.addView(body);
        c.addView(button("OK", 0xFF727272, new Runnable() {
            public void run() { dialog.dismiss(); }
        }));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(c);
        dialog.setContentView(scroll);
        dialog.show();
        dialog.getWindow().setLayout(-1, -2);
    }

    private void world() {
        onWorld = true;
        LinearLayout page = column();
        page.setGravity(Gravity.CENTER);
        page.addView(text(worldName(project()), 24));
        final SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        String[] names = {"Overworld", "Nether", "End"};
        String[] hints = {"X1", "Z1", "X2", "Z2"};
        final CheckBox[] use = new CheckBox[3];
        final EditText[][] fields = new EditText[3][4];
        for (int d = 0; d < 3; d++) {
            use[d] = new CheckBox(this);
            use[d].setText("Trim " + names[d]);
            use[d].setTextColor(Color.WHITE);
            use[d].setTextSize(21);
            use[d].setTypeface(Typeface.DEFAULT_BOLD);
            use[d].setShadowLayer(1, 3, 3, Color.BLACK);
            use[d].setSoundEffectsEnabled(false);
            use[d].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { sounds.play(click, 1, 1, 1, 0, 1); }
            });
            page.addView(use[d], new LinearLayout.LayoutParams(-2, -2));
            LinearLayout row = new LinearLayout(this);
            for (int i = 0; i < 4; i++) {
                final String key = d + "-" + i;
                EditText f = new EditText(this);
                f.setHint(hints[i]);
                f.setText(prefs.getString(key, ""));
                f.setGravity(Gravity.CENTER);
                f.setTextColor(Color.WHITE);
                f.setTextSize(20);
                f.setPadding(8, 28, 8, 28);
                f.setHintTextColor(Color.LTGRAY);
                f.setBackground(box(0xFF000000, 0xFFC0C0C0));
                f.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
                f.addTextChangedListener(new android.text.TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        prefs.edit().putString(key, s.toString()).apply();
                    }
                    public void afterTextChanged(android.text.Editable e) {}
                });
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
                cell.setMargins(6, 6, 6, 6);
                row.addView(f, cell);
                fields[d][i] = f;
            }
            page.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        page.addView(button("Trim", 0xFF3C8527, new Runnable() {
            public void run() {
                int[][] area = new int[3][];
                boolean any = false;
                try {
                    for (int d = 0; d < 3; d++) {
                        if (!use[d].isChecked()) continue;
                        any = true;
                        area[d] = new int[4];
                        for (int i = 0; i < 4; i++) area[d][i] = Integer.parseInt(fields[d][i].getText().toString());
                    }
                } catch (NumberFormatException e) { toast("Fill all four coordinates"); return; }
                if (!any) { toast("Tick at least one dimension"); return; }
                pending = area;
                confirm("Start trimming?", "Everything outside your coordinates will be removed from the new world file.",
                        "Trim", new Runnable() { public void run() { askPermission(); } });
            }
        }));
        page.addView(button("How to Use", 0xFF727272, new Runnable() {
            public void run() {
                info("How to Use Trim PE", "1. Import Your World\nImport your Minecraft Bedrock world into Trim PE.\n\n"
                        + "2. Select the Area to Keep\nOnly the area inside your coordinates is preserved. Everything outside is removed.\n"
                        + "Example: From X 100, Z 100 To X 200, Z 200.\n\n"
                        + "3. Start Trimming\nWait until it is completed.\n\n"
                        + "4. Open with Minecraft\nImport the trimmed world using Open with Minecraft.\n\n"
                        + "5. Check Your World\nExplore it to verify the trim.");
            }
        }));
        page.addView(button("Close World", 0xFFA02A2A, new Runnable() {
            public void run() {
                confirm("Close World?", "The opened copy and its coordinates will be cleared. Your original file is safe.",
                        "Close", new Runnable() {
                    public void run() {
                        remove(project());
                        prefs.edit().clear().apply();
                        home();
                    }
                });
            }
        }));
        show(page);
    }

    private void askPermission() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[] {android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 2);
        else trim();
    }

    private void confirm(String title, String message, String yes, final Runnable action) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = column();
        c.setBackgroundColor(0xFF202020);
        c.addView(text(title, 20));
        c.addView(text(message, 15));
        c.addView(button(yes, 0xFF3C8527, new Runnable() {
            public void run() { dialog.dismiss(); action.run(); }
        }));
        c.addView(button("Cancel", 0xFF727272, new Runnable() {
            public void run() { dialog.dismiss(); }
        }));
        dialog.setContentView(c);
        dialog.show();
        dialog.getWindow().setLayout(-1, -2);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED && pending != null) trim();
        else toast("Storage permission is needed to save the world");
    }

    private void loading(String title) {
        busy = true;
        LinearLayout page = column();
        page.setGravity(Gravity.CENTER);
        page.addView(text(title, 30));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        LayerDrawable look = new LayerDrawable(new Drawable[] {box(0xE0101010, Color.WHITE),
                new ClipDrawable(box(0xFF35C411, 0xFF1E1E1F), Gravity.LEFT, ClipDrawable.HORIZONTAL)});
        look.setId(0, android.R.id.background);
        look.setId(1, android.R.id.progress);
        bar.setProgressDrawable(look);
        FrameLayout holder = new FrameLayout(this);
        int height = (int) (48 * getResources().getDisplayMetrics().density);
        holder.addView(bar, new FrameLayout.LayoutParams(-1, height));
        percentText = text("0%", 22);
        holder.addView(percentText, new FrameLayout.LayoutParams(-1, height));
        page.addView(holder, wide());
        show(page);
    }

    private void progress(final int value) {
        runOnUiThread(new Runnable() {
            public void run() {
                bar.setProgress(value);
                percentText.setText(value + "%");
            }
        });
    }

    private void trim() {
        final int[][] area = pending;
        pending = null;
        loading("Trimming");
        new Thread(new Runnable() {
            public void run() {
                File out = new File(getCacheDir(), "out.db"), file = null;
                try {
                    remove(out);
                    String report = Trimmer.run(new File(project(), "db"), out, area, true, new Trimmer.Progress() {
                        public void update(String step, int percent) {
                            if (step.startsWith("Reading")) progress(percent * 40 / 100);
                            else if (step.startsWith("Writing")) progress(55 + percent * 30 / 100);
                            else progress(step.startsWith("Removing") ? 42 : step.endsWith("entities") ? 47 : 52);
                        }
                    });
                    progress(88);
                    File folder = new File(Environment.getExternalStorageDirectory(), "Trim PE");
                    if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cannot create Trim PE folder");
                    file = new File(folder, "TrimPE-" + worldName(project()).replaceAll("[\\\\/:*?\"<>|.]", "") + "-"
                            + System.currentTimeMillis() + ".mcworld");
                    ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file));
                    try {
                        for (File f : project().listFiles()) if (!f.getName().equals("db")) pack(zip, f, f.getName());
                        pack(zip, out, "db");
                    } finally { zip.close(); }
                    progress(100);
                    done(file, report + "\n\nSaved to: Trim PE/" + file.getName(), null);
                } catch (Throwable e) {
                    if (file != null) file.delete();
                    done(null, null, e instanceof OutOfMemoryError ? "World is too large for this phone" : e.getMessage());
                } finally { remove(out); }
            }
        }).start();
    }

    private void done(final File file, final String report, final String error) {
        runOnUiThread(new Runnable() {
            public void run() {
                busy = false;
                if (error != null) { world(); info("Failed", error); }
                else result(file, report);
            }
        });
    }

    private LinearLayout panel(int fill, int edge) {
        LinearLayout v = column();
        v.setPadding(32, 24, 32, 24);
        v.setBackground(box(fill, edge));
        return v;
    }

    private void line(LinearLayout into, String label, String value, int color) {
        android.text.SpannableString s = new android.text.SpannableString(label + value);
        s.setSpan(new android.text.style.ForegroundColorSpan(color), label.length(), s.length(), 0);
        TextView v = text("", 17);
        v.setText(s);
        v.setGravity(Gravity.LEFT);
        into.addView(v);
    }

    private Drawable grass() {
        Bitmap b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        for (int x = 0; x < 8; x++)
            for (int y = 0; y < 8; y++)
                b.setPixel(x, y, y < 2 + x % 2 ? ((x + y) % 3 == 0 ? 0xFF6FCF3F : 0xFF4FA82A)
                        : ((x * 3 + y) % 4 == 0 ? 0xFF6B4423 : 0xFF8B5A2B));
        BitmapDrawable d = new BitmapDrawable(getResources(), Bitmap.createScaledBitmap(b, 64, 64, false));
        d.setBounds(0, 0, 64, 64);
        return d;
    }

    private void result(final File file, final String report) {
        LinearLayout page = column();
        page.setGravity(Gravity.CENTER);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        Bitmap world = BitmapFactory.decodeFile(new File(project(), "world_icon.jpeg").getPath());
        if (world == null) icon.setImageResource(R.drawable.logo); else icon.setImageBitmap(world);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setBackground(box(0xFF202830, Color.WHITE));
        icon.setPadding(8, 8, 8, 8);
        int h = (int) (100 * getResources().getDisplayMetrics().density);
        top.addView(icon, new LinearLayout.LayoutParams(0, h, 1));
        TextView name = text("" + worldName(project()), 18);
        name.setBackground(box(0xF0202830, 0xFF8B95A0));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, h, 1);
        np.leftMargin = 20;
        top.addView(name, np);
        page.addView(top, wide());

        TextView complete = text("\u2714 Trim Complete!", 27);
        complete.setBackground(box(0xFF3C8527, 0xFF155205));
        complete.setPadding(16, 32, 16, 32);
        page.addView(complete, wide());

        String[] rows = report.split("\n");
        String[] icons = {"\uD83D\uDDD1 ", "\uD83D\uDCE6 ", "\uD83C\uDF00 "};
        LinearLayout stats = panel(0xF0202830, 0xFFB0B8C0);
        for (int i = 0; i < 3; i++) {
            int at = rows[i].indexOf(": ") + 2;
            line(stats, icons[i] + rows[i].substring(0, at), rows[i].substring(at), 0xFFFFD83D);
        }
        line(stats, "\u2705 Saved to: ", "Trim PE/", 0xFF5CF035);
        page.addView(stats, wide());

        page.addView(button("Read full report", 0xFF727272, new Runnable() {
            public void run() { info("Report", report); }
        }));
        Button open = button("Open with Minecraft", 0xFF3C8527, new Runnable() {
            public void run() { openInMinecraft(file); }
        });
        open.setCompoundDrawables(grass(), null, null, null);
        page.addView(open);
        page.addView(button("Done", 0xFF727272, new Runnable() {
            public void run() { world(); }
        }));
        show(page);
        View sheet = screen.getChildAt(2);
        sheet.setTranslationY(getResources().getDisplayMetrics().heightPixels);
        sheet.animate().translationY(0).setDuration(450);
    }

    private void openInMinecraft(File file) {
        Uri uri = new Uri.Builder().scheme("content").authority("com.prunetool.app.worlds")
                .appendPath(file.getName()).build();
        String[] types = {"application/octet-stream", null};
        for (String type : types) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW);
                if (type == null) i.setData(uri); else i.setDataAndType(uri, type);
                i.setPackage("com.mojang.minecraftpe");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(i);
                return;
            } catch (Exception e) {
                // try the next form
            }
        }
        try {
            Intent send = new Intent(Intent.ACTION_SEND).setType("application/octet-stream");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newRawUri(file.getName(), uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "Open with"));
        } catch (Exception e) {
            toast("Open the file from the Trim PE folder");
        }
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        if (request != PICK || code != RESULT_OK || data == null) return;
        final Uri uri = data.getData();
        loading("Opening World");
        percentText.setText("Please wait...");
        new Thread(new Runnable() {
            public void run() {
                String failure = null;
                try { importWorld(uri); }
                catch (Exception e) { failure = e.getMessage(); }
                final String error = failure;
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy = false;
                        if (error == null) world();
                        else { home(); info("Could not open world", error); }
                    }
                });
            }
        }).start();
    }

    private void importWorld(Uri uri) throws IOException {
        File temp = new File(root, ".import");
        remove(temp);
        temp.mkdirs();
        try {
            String base = temp.getCanonicalPath() + File.separator;
            ZipInputStream zip = new ZipInputStream(getContentResolver().openInputStream(uri));
            try {
                byte[] buffer = new byte[8192];
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    File out = new File(temp, entry.getName());
                    if (!out.getCanonicalPath().startsWith(base)) throw new IOException("Unsafe file path");
                    if (entry.isDirectory()) {
                        out.mkdirs();
                        continue;
                    }
                    out.getParentFile().mkdirs();
                    OutputStream output = new FileOutputStream(out);
                    try {
                        int n;
                        while ((n = zip.read(buffer)) > 0) output.write(buffer, 0, n);
                    } finally {
                        output.close();
                    }
                }
            } finally {
                zip.close();
            }
            if (!new File(temp, "level.dat").isFile() || !new File(temp, "db").isDirectory())
                throw new IOException("Not a Bedrock .mcworld file");
            remove(project());
            if (!temp.renameTo(project()))
                throw new IOException("Could not save project");
        } finally {
            remove(temp);
        }
    }

    private void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }

    private String worldName(File dir) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(
                    new FileInputStream(new File(dir, "levelname.txt")), "UTF-8"));
            try {
                String line = in.readLine();
                return line == null ? dir.getName() : line;
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return dir.getName();
        }
    }

    private void pack(ZipOutputStream zip, File f, String path) throws IOException {
        if (f.isDirectory()) {
            for (File child : f.listFiles()) pack(zip, child, path + "/" + child.getName());
            return;
        }
        zip.putNextEntry(new ZipEntry(path));
        InputStream in = new FileInputStream(f);
        try {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) zip.write(b, 0, n);
        } finally { in.close(); }
        zip.closeEntry();
    }

}
