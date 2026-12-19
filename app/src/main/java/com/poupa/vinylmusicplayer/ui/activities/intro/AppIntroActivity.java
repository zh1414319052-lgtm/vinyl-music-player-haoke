package com.poupa.vinylmusicplayer.ui.activities.intro;

import android.content.Context;
import android.os.Bundle;

import com.heinrichreimersoftware.materialintro.app.IntroActivity;
import com.heinrichreimersoftware.materialintro.slide.SimpleSlide;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.util.AppLocaleHelper;

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
public class AppIntroActivity extends IntroActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setButtonCtaVisible(true);
        setButtonNextVisible(false);
        setButtonBackVisible(false);

        setButtonCtaTintMode(BUTTON_CTA_TINT_MODE_TEXT);

        final android.view.View ctaSwitcher = findViewById(com.heinrichreimersoftware.materialintro.R.id.mi_button_cta);
        if (ctaSwitcher != null) {
            ctaSwitcher.post(() -> {
                final float density = getResources().getDisplayMetrics().density;
                final android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
                bg.setColor(androidx.core.content.ContextCompat.getColor(this, R.color.vinyl_studio_amber));
                bg.setCornerRadius(24f * density);
                final int textColor = androidx.core.content.ContextCompat.getColor(this, R.color.vinyl_studio_on_amber);
                final int hPad = Math.round(28f * density);
                if (ctaSwitcher instanceof android.view.ViewGroup group) {
                    for (int i = 0; i < group.getChildCount(); i++) {
                        final android.view.View child = group.getChildAt(i);
                        if (child instanceof android.widget.Button btn) {
                            btn.setBackground(bg.getConstantState() != null ? bg.getConstantState().newDrawable().mutate() : bg);
                            btn.setTextColor(textColor);
                            btn.setAllCaps(false);
                            btn.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                            btn.setPadding(hPad, 0, hPad, 0);
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                                btn.setStateListAnimator(null);
                            }
                        }
                    }
                }
            });
        }

        addSlide(new SimpleSlide.Builder()
                .title(R.string.app_name)
                .description(R.string.welcome_to_vinyl_music_player)
                .image(R.drawable.icon_web)
                .background(R.color.vinyl_studio_bg)
                .backgroundDark(R.color.vinyl_studio_surface_deep)
                .layout(R.layout.fragment_simple_slide_large_image)
                .build());
        addSlide(new SimpleSlide.Builder()
                .title(R.string.label_playing_queue)
                .description(R.string.open_playing_queue_instruction)
                .image(R.drawable.tutorial_queue_swipe_up)
                .background(R.color.vinyl_studio_surface_card)
                .backgroundDark(R.color.vinyl_studio_bg)
                .layout(R.layout.fragment_simple_slide_large_image)
                .build());
        addSlide(new SimpleSlide.Builder()
                .title(R.string.label_playing_queue)
                .description(R.string.rearrange_playing_queue_instruction)
                .image(R.drawable.tutorial_rearrange_queue)
                .background(R.color.vinyl_studio_surface_elevated)
                .backgroundDark(R.color.vinyl_studio_bg)
                .layout(R.layout.fragment_simple_slide_large_image)
                .build());
    }
}
