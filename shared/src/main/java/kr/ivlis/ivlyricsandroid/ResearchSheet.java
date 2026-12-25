package kr.ivlis.ivlyricsandroid;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BulletSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What research found about a song, as one page to read: headings, paragraphs, pictures and sources. The
 * text has its own size, kept while the app runs.
 */
final class ResearchSheet extends SettingsSheet {
    interface Host {
        String ui(String key);

        void open(String url);

        void regenerate();

        /** Loads a picture in the background and hands it over on the main thread. */
        void loadPicture(String url, PictureListener listener);
    }

    interface PictureListener {
        void onPicture(Bitmap picture);
    }

    private static final int SIDE = 24;
    private static final float SMALLEST = 0.8f;
    private static final float LARGEST = 1.4f;
    private static float textScale = 1f;

    private final SettingsKit kit;
    private final Host host;
    private final LinearLayout page;
    private final Button regenerate;
    private final Button smaller;
    private final Button larger;
    /** Pictures of this song: research arrives in parts, and each part draws the page again. */
    private final Map<String, Bitmap> pictures = new HashMap<>();
    private AiLyricsRepository.TmiInfo info;
    private boolean generating;
    private boolean loading;

    ResearchSheet(Context context, SettingsKit kit, Host host, String title, String artist, Bitmap cover) {
        super(context, kit, null, null);
        this.kit = kit;
        this.host = host;
        setPaneTitle(host.ui("tmi.title"));
        fillHeight();
        LinearLayout head = titleRow();
        ImageView picture = new ImageView(context);
        picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.setBackgroundColor(kit.p.surface2);
        round(picture, 10);
        if (cover != null) picture.setImageBitmap(cover);
        picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(picture, new LinearLayout.LayoutParams(kit.dp(48), kit.dp(48)));
        LinearLayout names = kit.vertical();
        TextView song = oneLine(kit.text(title, 17f, kit.p.text, kit.bold));
        SettingsKit.heading(song);
        names.addView(song, SettingsKit.matchWrap());
        names.addView(oneLine(kit.text(artist, 14f, kit.p.text2, kit.regular)),
                SettingsKit.topMargin(SettingsKit.matchWrap(), kit.dp(5)));
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nameParams.setMarginStart(kit.dp(14));
        nameParams.setMarginEnd(kit.dp(8));
        head.addView(names, nameParams);
        addCloseButton(host.ui("button.close"));

        page = body();
        page.setPaddingRelative(kit.dp(SIDE), kit.dp(4), kit.dp(SIDE), kit.dp(12));

        LinearLayout actions = kit.horizontal();
        smaller = sizeButton("A−", 14f, -0.1f);
        larger = sizeButton("A+", 18f, 0.1f);
        actions.addView(smaller, new LinearLayout.LayoutParams(kit.dp(52), kit.dp(48)));
        LinearLayout.LayoutParams largerParams = new LinearLayout.LayoutParams(kit.dp(52), kit.dp(48));
        largerParams.setMarginStart(kit.dp(6));
        actions.addView(larger, largerParams);
        regenerate = kit.button(host.ui("tmi.regenerate"), SettingsKit.BUTTON_NORMAL, "reset");
        regenerate.setOnClickListener(view -> host.regenerate());
        LinearLayout.LayoutParams regenerateParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        regenerateParams.setMarginStart(kit.dp(6));
        actions.addView(regenerate, regenerateParams);
        setFooter(actions);
        updateSizeButtons();
    }

    private Button sizeButton(String label, float sizeSp, float step) {
        Button button = kit.button(label, SettingsKit.BUTTON_NORMAL, null);
        button.setTextSize(sizeSp);
        button.setPadding(0, 0, 0, 0);
        button.setOnClickListener(view -> {
            textScale = Math.max(SMALLEST, Math.min(LARGEST, Math.round((textScale + step) * 10f) / 10f));
            updateSizeButtons();
            if (info != null) draw();
        });
        return button;
    }

    private void updateSizeButtons() {
        setEnabled(smaller, textScale > SMALLEST);
        setEnabled(larger, textScale < LARGEST);
    }

    private static void setEnabled(View button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.45f);
    }

    void showLoading(String message) {
        setEnabled(regenerate, false);
        info = null;
        loading = true;
        page.removeAllViews();
        add(kit.busyLine(message), 0);
        add(new SkeletonText(getContext(), kit), 20);
    }

    void showError(String message) {
        setEnabled(regenerate, true);
        info = null;
        page.removeAllViews();
        add(text(host.ui("tmi.error_fetch"), 17f, kit.p.text, kit.semi), 4);
        add(text(message == null || message.trim().isEmpty() ? host.ui("tmi.no_data") : message, 15f, kit.p.text2, kit.regular), 10);
        arrive();
    }

    void showInfo(AiLyricsRepository.TmiInfo next, boolean more) {
        info = next;
        generating = more;
        setEnabled(regenerate, !more);
        draw();
        arrive();
    }

    /** Research goes on without a web search. */
    void warnWithoutSearch() {
        LinearLayout.LayoutParams params = SettingsKit.matchWrap();
        params.topMargin = kit.dp(12);
        params.bottomMargin = kit.dp(4);
        page.addView(kit.note(host.ui("research.web_fallback_warning"), SettingsKit.TONE_WARN), Math.min(1, page.getChildCount()), params);
    }

    /** The first text fades in where the bars were; later parts of the same page do not. */
    private void arrive() {
        if (!loading) return;
        loading = false;
        if (!SettingsMotion.enabled(page)) return;
        page.setAlpha(0f);
        page.animate().alpha(1f).setDuration(SettingsMotion.EXPAND_MS).start();
    }

    private void draw() {
        page.removeAllViews();
        if (info == null || !info.hasContent()) {
            add(text(host.ui("tmi.no_data"), 15.5f, kit.p.text2, kit.regular), 4);
            return;
        }
        add(text(host.ui("tmi.disclaimer"), 13f, kit.p.text3, kit.regular), 0);
        if (info.webSearchFallback) warnWithoutSearch();
        if (info.research != null) drawDocument(info.research);
        else drawFacts();
        if (generating) add(kit.busyLine(host.ui("research.generating_more")), 24);
    }

    private void drawFacts() {
        if (!info.description.isEmpty()) add(prose(info.description), 16);
        if (!info.trivia.isEmpty()) {
            heading(host.ui("tmi.did_you_know"));
            for (String fact : info.trivia) add(bullet(fact), 12);
        }
        if (!info.confidence.isEmpty()) {
            add(text(host.ui("tmi.confidence_format").replace("%s", info.confidence), 13f, kit.p.text3, kit.regular), 20);
        }
        drawSources(host.ui("tmi.verified_sources"), info.verifiedSources);
        drawSources(host.ui("tmi.related_sources"), info.relatedSources);
        drawSources(host.ui("tmi.other_sources"), info.otherSources);
    }

    private void drawDocument(ResearchDocument research) {
        if (!research.hook.isEmpty()) add(text(research.hook, 20f, kit.p.text, kit.bold), 18);
        if (!research.thesis.isEmpty() || !research.thesisExpanded.isEmpty()) {
            add(label(host.ui("research.thesis")), 24);
            if (!research.thesis.isEmpty()) add(text(research.thesis, 16.5f, kit.p.text, kit.semi), 8);
            if (!research.thesisExpanded.isEmpty()) add(prose(research.thesisExpanded), 12);
        }
        for (ResearchDocument.MediaItem media : research.mediaGallery) drawPicture(media);
        for (ResearchDocument.Section section : research.sections) {
            if (section == null || !section.hasContent()) continue;
            String name = host.ui("research.section." + section.id);
            if (name.equals("research.section." + section.id)) name = section.headline;
            boolean titled = !section.headline.isEmpty() && !section.headline.equals(name);
            if (titled) {
                add(label(name), 36);
                TextView headline = text(section.headline, 19f, kit.p.text, kit.bold);
                SettingsKit.heading(headline);
                add(headline, 8);
            } else {
                heading(name);
            }
            for (String paragraph : section.paragraphs) add(prose(paragraph), 12);
            for (String detail : section.details) add(bullet(detail), 10);
        }
        if (!research.pullQuote.isEmpty()) add(text("“" + research.pullQuote + "”", 20f, kit.p.text, kit.semi), 36);
        if (!research.funFacts.isEmpty()) {
            heading(host.ui("research.fun_facts"));
            for (ResearchDocument.Fact fact : research.funFacts) {
                if (!fact.title.isEmpty()) add(text(fact.title, 16f, kit.p.text, kit.semi), 18);
                if (!fact.body.isEmpty()) add(prose(fact.body), fact.title.isEmpty() ? 18 : 6);
                if (!fact.whyInteresting.isEmpty()) add(text(fact.whyInteresting, 15f, kit.p.text2, kit.regular), 6);
                footnote(fact.sourceUrl);
            }
        }
        if (!research.timeline.isEmpty()) {
            heading(host.ui("research.timeline"));
            for (ResearchDocument.TimelineEvent event : research.timeline) {
                if (!event.date.isEmpty()) add(text(event.date, 13.5f, kit.p.accentText, kit.semi), 18);
                if (!event.event.isEmpty()) add(prose(event.event), event.date.isEmpty() ? 18 : 5);
                if (!event.whyItMatters.isEmpty()) add(text(event.whyItMatters, 15f, kit.p.text2, kit.regular), 5);
                footnote(event.sourceUrl);
            }
        }
        if (!research.sources.isEmpty()) {
            heading(host.ui("research.sources"));
            for (ResearchDocument.Source source : research.sources) source(source.displayTitle(), source.url);
        }
    }

    private void drawPicture(ResearchDocument.MediaItem media) {
        if (media == null || media.imageUrl.isEmpty()) return;
        ImageView picture = new ImageView(getContext());
        picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.setBackgroundColor(kit.p.surface2);
        round(picture, 16);
        String target = media.url.isEmpty() ? media.sourceUrl : media.url;
        if (!target.isEmpty()) {
            picture.setFocusable(true);
            picture.setContentDescription(media.title.isEmpty() ? host.ui("research.source_note") : media.title);
            picture.setOnClickListener(view -> host.open(target));
            SettingsKit.buttonRole(picture);
        }
        page.addView(picture, SettingsKit.topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, kit.dp(190)), kit.dp(28)));
        if (!media.title.isEmpty()) add(text(media.title, 13f, kit.p.text3, kit.regular), 10);
        Bitmap known = pictures.get(media.imageUrl);
        if (known != null) {
            picture.setImageBitmap(known);
            return;
        }
        host.loadPicture(media.imageUrl, bitmap -> {
            pictures.put(media.imageUrl, bitmap);
            if (!picture.isAttachedToWindow()) return;
            picture.setImageBitmap(bitmap);
            if (!SettingsMotion.enabled(picture)) return;
            picture.setImageAlpha(0);
            android.animation.ValueAnimator fade = android.animation.ValueAnimator.ofInt(0, 255);
            fade.setDuration(SettingsMotion.EXPAND_MS);
            fade.addUpdateListener(animation -> picture.setImageAlpha((int) animation.getAnimatedValue()));
            fade.start();
        });
    }

    private void drawSources(String title, List<AiLyricsRepository.TmiSource> sources) {
        if (sources == null || sources.isEmpty()) return;
        heading(title);
        for (AiLyricsRepository.TmiSource source : sources) {
            if (source != null && !source.url.isEmpty()) source(source.displayTitle(), source.url);
        }
    }

    private void source(String title, String url) {
        if (url.isEmpty()) return;
        String site;
        try {
            String name = new URI(url).getHost();
            site = name == null ? "" : name.replaceFirst("^www\\.", "");
        } catch (Exception ignored) {
            site = "";
        }
        Button row = kit.actionRow(title, site.equals(title) ? null : site, SettingsKit.ACTION_LINK);
        row.setPaddingRelative(0, kit.dp(12), 0, kit.dp(12));
        row.setOnClickListener(view -> host.open(url));
        add(row, 2);
    }

    /** A small link to where one statement comes from. */
    private void footnote(String url) {
        if (url.isEmpty()) return;
        TextView link = text(host.ui("research.source_note"), 13.5f, kit.p.accentText, kit.semi);
        link.setGravity(android.view.Gravity.CENTER_VERTICAL);
        link.setMinHeight(kit.dp(48));
        link.setFocusable(true);
        link.setOnClickListener(view -> host.open(url));
        SettingsKit.buttonRole(link);
        add(link, -8);
    }

    private void heading(String value) {
        TextView view = text(value, 19f, kit.p.text, kit.bold);
        SettingsKit.heading(view);
        add(view, 36);
    }

    private TextView label(String value) {
        return text(value, 13.5f, kit.p.text3, kit.semi);
    }

    private TextView prose(String value) {
        return text(value, 15.5f, kit.p.text, kit.regular);
    }

    private TextView bullet(String value) {
        TextView view = prose(value);
        SpannableString item = new SpannableString(view.getText());
        item.setSpan(new BulletSpan(kit.dp(12), kit.p.text3), 0, item.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        view.setText(item);
        return view;
    }

    private TextView text(String value, float sizeSp, int color, Typeface typeface) {
        TextView view = kit.text(value == null ? "" : value.trim(), sizeSp * textScale, color, typeface);
        view.setLineSpacing(kit.dp(sizeSp * 0.36f), 1f);
        // Research is written in the language of the translations, and its lines break by the rules of that one.
        if (info != null && !TextUtils.isEmpty(info.targetLang)) view.setTextLocale(Locale.forLanguageTag(info.targetLang));
        return view;
    }

    private void add(View view, int topDp) {
        page.addView(view, SettingsKit.topMargin(SettingsKit.matchWrap(), kit.dp(topDp)));
    }

    private static TextView oneLine(TextView view) {
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private void round(View view, int radiusDp) {
        float radius = kit.dp(radiusDp);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View target, Outline outline) {
                outline.setRoundRect(0, 0, target.getWidth(), target.getHeight(), radius);
            }
        });
        view.setClipToOutline(true);
    }
}
