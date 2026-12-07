package com.example.internshipms;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.example.internshipms.databinding.ActivityOnboardingBinding;
import com.example.internshipms.session.SessionManager;

import java.util.Arrays;
import java.util.List;

/**
 * Clean minimalist 3-slide Material 3 onboarding for Job Management System.
 * Finishes directly into LoginActivity and is shown once on first app launch.
 */
public class OnboardingActivity extends AppCompatActivity {

    private static final class Slide {
        final @DrawableRes int illustrationRes;
        final String title;
        final String description;

        Slide(@DrawableRes int illustrationRes, String title, String description) {
            this.illustrationRes = illustrationRes;
            this.title = title;
            this.description = description;
        }
    }

    private ActivityOnboardingBinding binding;
    private List<Slide> slides;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.main, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        slides = Arrays.asList(
                new Slide(
                        R.drawable.onboarding_slide_1,
                        "Discover Verified Jobs",
                        "Explore verified job opportunities tailored to your skills and apply in seconds from anywhere."
                ),
                new Slide(
                        R.drawable.onboarding_slide_2,
                        "Smart Hiring Made Simple",
                        "Publish job openings, review candidate resumes, and shortlist top talent effortlessly in one place."
                ),
                new Slide(
                        R.drawable.onboarding_slide_3,
                        "Make Connections",
                        "Message employers and candidates directly, confirm interview schedules, and never miss an update."
                )
        );

        binding.vpOnboarding.setAdapter(new SlideAdapter(slides));
        binding.vpOnboarding.setPageTransformer((page, position) -> {
            float abs = Math.abs(position);
            page.setAlpha(Math.max(0.25f, 1f - abs * 0.75f));
            View img = page.findViewById(R.id.ivSlideIllustration);
            if (img != null) {
                img.setTranslationX(-position * page.getWidth() * 0.12f);
            }
        });

        setupDots(0);
        binding.llDots.post(() -> setupDots(binding.vpOnboarding.getCurrentItem()));

        binding.vpOnboarding.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                setupDots(position);
                boolean isLast = position == slides.size() - 1;
                binding.btnNext.setText(isLast ? "Get Started" : "Next");
                binding.btnSkip.setVisibility(isLast ? View.INVISIBLE : View.VISIBLE);
            }
        });

        binding.btnSkip.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            finishToLogin();
        });

        binding.btnNext.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            int current = binding.vpOnboarding.getCurrentItem();
            if (current < slides.size() - 1) {
                binding.vpOnboarding.setCurrentItem(current + 1, true);
            } else {
                finishToLogin();
            }
        });
    }

    private void setupDots(int activeIndex) {
        binding.llDots.removeAllViews();
        int count = slides.size();
        for (int i = 0; i < count; i++) {
            boolean active = i == activeIndex;
            View dot = new View(this);
            int size = dp(8);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(dp(4), 0, dp(4), 0);
            dot.setLayoutParams(params);

            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(active ? Color.parseColor("#059669") : Color.parseColor("#A7F3D0"));
            dot.setBackground(bg);
            binding.llDots.addView(dot);
        }
    }

    private void finishToLogin() {
        SessionManager.get(this).setOnboardingDone(true);
        Intent loginIntent = new Intent(this, LoginActivity.class);
        loginIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(loginIntent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class SlideAdapter extends RecyclerView.Adapter<SlideAdapter.Holder> {
        private final List<Slide> items;

        SlideAdapter(List<Slide> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_onboarding_slide, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Slide s = items.get(position);
            h.ivSlideIllustration.setImageResource(s.illustrationRes);
            h.tvSlideTitle.setText(s.title);
            h.tvSlideDescription.setText(s.description);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final ImageView ivSlideIllustration;
            final TextView tvSlideTitle;
            final TextView tvSlideDescription;

            Holder(@NonNull View v) {
                super(v);
                ivSlideIllustration = v.findViewById(R.id.ivSlideIllustration);
                tvSlideTitle = v.findViewById(R.id.tvSlideTitle);
                tvSlideDescription = v.findViewById(R.id.tvSlideDescription);
            }
        }
    }
}
