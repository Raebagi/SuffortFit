package com.daelim.supportfit.program;

import com.daelim.supportfit.api.error.RateLimitExceeded;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.HandlerInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
class PublicNoticeLimit implements WebMvcConfigurer {
    private static final long MINUTE = Duration.ofMinutes(1).toNanos();
    private final int maximum;
    private long started = System.nanoTime();
    private int used;

    PublicNoticeLimit(@Value("${supportfit.notices.max-reads-per-minute:600}") int maximum) {
        if (maximum < 1) throw new IllegalArgumentException("공개 공고 조회 한도는 양수여야 합니다.");
        this.maximum = maximum;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                reserve(System.nanoTime());
                return true;
            }
        }).addPathPatterns("/api/v1/official-notices","/api/v1/official-notices/**");
    }

    synchronized void reserve(long now) {
        long elapsed = now - started;
        if (elapsed >= MINUTE) {
            started = now;
            elapsed = 0;
            used = 0;
        }
        if (used >= maximum) throw new RateLimitExceeded(Math.max(1,(MINUTE - elapsed + 999_999_999L)/1_000_000_000L));
        used++;
    }
}
