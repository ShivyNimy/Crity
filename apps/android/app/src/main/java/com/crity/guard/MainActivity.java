package com.crity.guard;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private static final int INK = Color.rgb(20, 37, 43);
    private static final int MUTED = Color.rgb(98, 114, 113);
    private static final int PAPER = Color.rgb(243, 245, 239);
    private static final int LIME = Color.rgb(217, 247, 123);
    private static final int CARD = Color.WHITE;
    private static final int REQUEST_FOLDER = 4101;
    private static final int REQUEST_FILES = 4102;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService scanExecutor = Executors.newSingleThreadExecutor();
    private final List<Uri> selectedFiles = new ArrayList<>();
    private Uri selectedTree;
    private String selectedFolderName = "";
    private AtomicBoolean cancelSignal;

    private TextView selectionText;
    private TextView statusText;
    private TextView resultText;
    private Button scanButton;
    private Button cancelButton;
    private Button chooseFolderButton;
    private Button chooseFilesButton;
    private Button selfTestButton;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PAPER);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(24), dp(22), dp(30));
        if (Build.VERSION.SDK_INT >= 35) {
            page.setOnApplyWindowInsetsListener((view, insets) -> {
                view.setPadding(dp(22) + insets.getSystemWindowInsetLeft(),
                        dp(24) + insets.getSystemWindowInsetTop(),
                        dp(22) + insets.getSystemWindowInsetRight(),
                        dp(30) + insets.getSystemWindowInsetBottom());
                return insets;
            });
        }
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        addText(page, "CRITY GUARD  /  ANDROID", 12,
                Color.rgb(83, 111, 55), true, 0, 0);
        addText(page, "Scan files on this device.", 29, INK, true, 12, 0);
        addText(page,
                "Crity's own offline scanner checks only the files or folders you choose. It does not hand work to Play Protect or another antivirus. Android keeps other apps' private data inaccessible, so this app cannot scan every installed app.",
                14, MUTED, false, 10, 0);

        LinearLayout card = makeCard();
        addView(page, card, 0, 20, 0, 0);
        addText(card, "CHOOSE WHAT TO SCAN", 11,
                Color.rgb(83, 111, 55), true, 0, 0);
        addText(card,
                "Grant read access to a folder or select files. Crity sends no file or scan data; a cloud-backed provider may download its selected file using that provider's service.",
                13, MUTED, false, 8, 0);

        LinearLayout pickerRow = new LinearLayout(this);
        pickerRow.setOrientation(LinearLayout.HORIZONTAL);
        addView(card, pickerRow, 0, 14, 0, 0);
        chooseFolderButton = makeButton("Choose folder", true);
        chooseFilesButton = makeButton("Choose files", false);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.setMargins(0, 0, dp(6), 0);
        pickerRow.addView(chooseFolderButton, half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half2.setMargins(dp(6), 0, 0, 0);
        pickerRow.addView(chooseFilesButton, half2);

        selectionText = addText(card, "Nothing selected yet.", 12, MUTED, false, 12, 0);
        selectionText.setMaxLines(4);

        scanButton = makeButton("Start local scan", true);
        scanButton.setEnabled(false);
        scanButton.setAlpha(0.55f);
        addView(card, scanButton, 0, 14, 0, 0);
        cancelButton = makeButton("Cancel scan", false);
        cancelButton.setVisibility(View.GONE);
        addView(card, cancelButton, 0, 8, 0, 0);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(View.GONE);
        addView(card, progressBar, 0, 12, 0, 0);

        statusText = addText(card, "Ready. Choose a folder or one or more files.",
                13, MUTED, false, 12, 0);
        statusText.setMaxLines(5);

        LinearLayout resultCard = makeCard();
        addView(page, resultCard, 0, 14, 0, 0);
        addText(resultCard, "SCAN RESULTS", 11,
                Color.rgb(83, 111, 55), true, 0, 0);
        resultText = addText(resultCard,
                "No scan has run yet. A file reported as ‘not detected’ is not proof that it is safe.",
                12, MUTED, false, 10, 0);
        resultText.setTextIsSelectable(true);
        resultText.setMaxLines(200);

        selfTestButton = makeButton("Test the local signature engine", false);
        addView(page, selfTestButton, 0, 14, 0, 0);
        addText(page,
                "Built-in coverage is deliberately transparent: an exact EICAR anti-malware test signature and a small set of script-behavior heuristics. Heuristic results need human review. This is not a full antivirus product and cannot detect every real threat.",
                12, MUTED, false, 14, 0);
        addText(page, "No sign-in · no analytics · no network scanner calls", 11,
                Color.rgb(105, 121, 105), true, 18, 0);

        chooseFolderButton.setOnClickListener(view -> chooseFolder());
        chooseFilesButton.setOnClickListener(view -> chooseFiles());
        scanButton.setOnClickListener(view -> startScan());
        cancelButton.setOnClickListener(view -> requestCancel());
        selfTestButton.setOnClickListener(view -> runSelfTest());

        setContentView(scroll);
    }

    private void chooseFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_FOLDER);
        } catch (Exception exception) {
            Toast.makeText(this, "The system file picker is not available.", Toast.LENGTH_LONG).show();
        }
    }

    private void chooseFiles() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_FILES);
        } catch (Exception exception) {
            Toast.makeText(this, "The system file picker is not available.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        int grantFlags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
        try {
            if (requestCode == REQUEST_FOLDER) {
                Uri tree = data.getData();
                if (tree == null) return;
                try {
                    getContentResolver().takePersistableUriPermission(tree, grantFlags);
                } catch (SecurityException ignored) {
                    // The temporary grant remains valid for this app session.
                }
                selectedTree = tree;
                selectedFiles.clear();
                selectedFolderName = tree.getLastPathSegment() == null
                        ? "selected folder" : tree.getLastPathSegment();
            } else if (requestCode == REQUEST_FILES) {
                selectedTree = null;
                selectedFolderName = "";
                selectedFiles.clear();
                if (data.getClipData() != null) {
                    for (int index = 0; index < data.getClipData().getItemCount(); index++) {
                        Uri uri = data.getClipData().getItemAt(index).getUri();
                        persistReadGrant(uri, grantFlags);
                        selectedFiles.add(uri);
                    }
                } else if (data.getData() != null) {
                    Uri uri = data.getData();
                    persistReadGrant(uri, grantFlags);
                    selectedFiles.add(uri);
                }
            }
        } catch (RuntimeException exception) {
            Toast.makeText(this, "Could not keep access to that selection. Please choose it again.",
                    Toast.LENGTH_LONG).show();
        }
        updateSelectionText();
    }

    private void persistReadGrant(Uri uri, int flags) {
        try {
            getContentResolver().takePersistableUriPermission(uri, flags);
        } catch (SecurityException ignored) {
            // A non-persistable provider grant is still usable for this session.
        }
    }

    private void updateSelectionText() {
        List<String> selected = new ArrayList<>();
        if (selectedTree != null) selected.add("Folder: " + selectedFolderName);
        if (!selectedFiles.isEmpty()) selected.add("Files selected: " + selectedFiles.size());
        selectionText.setText(selected.isEmpty() ? "Nothing selected yet." : joinLines(selected));
        boolean hasSelection = selectedTree != null || !selectedFiles.isEmpty();
        scanButton.setEnabled(hasSelection);
        scanButton.setAlpha(hasSelection ? 1f : 0.55f);
        statusText.setText(hasSelection ? "Selection ready. Start a scan when you are ready."
                : "Ready. Choose a folder or one or more files.");
    }

    private void startScan() {
        if (selectedTree == null && selectedFiles.isEmpty()) return;
        cancelSignal = new AtomicBoolean(false);
        setBusy(true);
        resultText.setText("Scanning selected items…\nNo finding means only that this limited local engine did not match its built-in checks.");
        statusText.setText("Starting local scan…");
        final Uri tree = selectedTree;
        final List<Uri> files = new ArrayList<>(selectedFiles);
        final AtomicBoolean cancellation = cancelSignal;
        scanExecutor.execute(() -> {
            ScannerEngine.Summary summary = new ScannerEngine.Summary();
            if (tree != null) {
                ScannerEngine.Summary folderSummary = ScannerEngine.scanTree(getContentResolver(), tree,
                        cancellation, message -> postStatus(message));
                merge(summary, folderSummary);
            }
            if (!cancellation.get() && !files.isEmpty()) {
                ScannerEngine.Summary fileSummary = ScannerEngine.scanFiles(getContentResolver(), files,
                        cancellation, message -> postStatus(message));
                merge(summary, fileSummary);
            }
            summary.cancelled = summary.cancelled || cancellation.get();
            mainHandler.post(() -> showSummary(summary));
        });
    }

    private void merge(ScannerEngine.Summary target, ScannerEngine.Summary source) {
        target.scanned += source.scanned;
        target.notDetected += source.notDetected;
        target.signatureFindings += source.signatureFindings;
        target.suspiciousFindings += source.suspiciousFindings;
        target.errors += source.errors;
        target.skipped += source.skipped;
        target.cancelled = target.cancelled || source.cancelled;
        for (String finding : source.findings) {
            if (target.findings.size() < 101) target.findings.add(finding);
        }
    }

    private void showSummary(ScannerEngine.Summary summary) {
        cancelSignal = null;
        setBusy(false);
        StringBuilder text = new StringBuilder(summary.headline());
        if (summary.cancelled) text.append("\nScan cancelled; remaining items were not checked.");
        if (summary.findings.isEmpty()) {
            text.append("\n\nNo signature or supported heuristic matched. This is not a clean bill of health.");
        } else {
            text.append("\n\n").append(joinLines(summary.findings));
        }
        resultText.setText(text.toString());
        statusText.setText(summary.cancelled ? "Scan stopped by you."
                : "Local scan finished. Review any signature match, heuristic, error, or skipped item.");
    }

    private void requestCancel() {
        if (cancelSignal != null) {
            cancelSignal.set(true);
            statusText.setText("Cancelling… finishing the current read safely.");
            cancelButton.setEnabled(false);
        }
    }

    private void runSelfTest() {
        setBusy(true);
        statusText.setText("Running the safe in-memory signature self-test…");
        scanExecutor.execute(() -> {
            boolean passed = ScannerEngine.selfTest();
            mainHandler.post(() -> {
                setBusy(false);
                if (passed) {
                    statusText.setText("Self-test passed: Crity's own signature engine recognized the harmless EICAR test string.");
                    resultText.setText("Engine self-test: PASS\nThe EICAR string is a harmless standardized test pattern, not a real virus. It was checked in memory and no file was created.");
                } else {
                    statusText.setText("Self-test failed. The built-in signature did not match its test sample.");
                    resultText.setText("Engine self-test: FAIL");
                }
            });
        });
    }

    private void postStatus(String message) {
        mainHandler.post(() -> statusText.setText(message));
    }

    private void setBusy(boolean busy) {
        chooseFolderButton.setEnabled(!busy);
        chooseFilesButton.setEnabled(!busy);
        selfTestButton.setEnabled(!busy);
        scanButton.setEnabled(!busy && (selectedTree != null || !selectedFiles.isEmpty()));
        scanButton.setAlpha(scanButton.isEnabled() ? 1f : 0.55f);
        cancelButton.setVisibility(busy && cancelSignal != null ? View.VISIBLE : View.GONE);
        cancelButton.setEnabled(true);
        progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(rounded(CARD, dp(18)));
        return card;
    }

    private TextView addText(LinearLayout parent, String value, int sizeSp, int color,
                             boolean bold, int topMarginDp, int bottomMarginDp) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sizeSp);
        text.setTextColor(color);
        text.setLineSpacing(dp(3), 1.02f);
        text.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        addView(parent, text, 0, topMarginDp, 0, bottomMarginDp);
        return text;
    }

    private Button makeButton(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(INK);
        button.setMinHeight(dp(48));
        button.setPadding(dp(10), dp(8), dp(10), dp(8));
        button.setBackground(rounded(primary ? LIME : Color.rgb(239, 243, 234), dp(14)));
        button.setCompoundDrawablePadding(dp(4));
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? LIME : Color.rgb(239, 243, 234)));
        return button;
    }

    private GradientDrawable rounded(int color, int radiusPx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radiusPx);
        return drawable;
    }

    private void addView(LinearLayout parent, View child, int horizontalMarginDp,
                         int topMarginDp, int endMarginDp, int bottomMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(horizontalMarginDp), dp(topMarginDp), dp(endMarginDp), dp(bottomMarginDp));
        parent.addView(child, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String joinLines(List<String> lines) {
        StringBuilder output = new StringBuilder();
        for (String line : lines) {
            if (output.length() > 0) output.append("\n");
            output.append(line);
        }
        return output.toString();
    }

    @Override
    protected void onDestroy() {
        if (cancelSignal != null) cancelSignal.set(true);
        scanExecutor.shutdownNow();
        super.onDestroy();
    }
}
