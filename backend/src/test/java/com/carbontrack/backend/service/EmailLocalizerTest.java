package com.carbontrack.backend.service;

import com.carbontrack.backend.entity.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EmailLocalizerTest {

    @Test
    void allNineLanguagesReturnLocalizedCopyAndArabicIsRtl() {
        List<String> langs = List.of("en", "ta", "hi", "es", "fr", "de", "ar", "zh", "ja");
        for (String lang : langs) {
            EmailLocalizer.EmailCopy copy = EmailLocalizer.forLang(lang);
            assertNotNull(copy.welcomeSubject());
            assertFalse(copy.welcomeSubject().isBlank());
            assertFalse(copy.activityDefaultTip().isBlank());
            assertFalse(copy.openDashboard().isBlank());
            if (!"en".equals(lang)) {
                assertNotEquals(EmailLocalizer.forLang("en").openDashboard(), copy.openDashboard(),
                        "Expected translated button for " + lang);
            }
        }
        assertTrue(EmailLocalizer.isRtl("ar"));
        assertTrue(EmailLocalizer.isRtl("ar-SA"));
        assertFalse(EmailLocalizer.isRtl("ta"));
        assertFalse(EmailLocalizer.isRtl("en"));
    }

    @Test
    void normalizeAndPreferencesJsonMergePreserveExistingFields() {
        assertEquals("ta", EmailLocalizer.normalize("ta-IN"));
        assertEquals("zh", EmailLocalizer.normalize("zh_CN"));
        assertEquals("en", EmailLocalizer.normalize("unknown-lang"));
        assertEquals("en", EmailLocalizer.normalize(null));

        String merged = EmailLocalizer.withLanguage("{\"preferredUnit\":\"km\",\"goalVisibility\":true}", "ta-IN");
        assertTrue(merged.contains("\"preferredUnit\":\"km\""));
        assertTrue(merged.contains("\"goalVisibility\":true"));
        assertTrue(merged.contains("\"language\":\"ta\""));

        User user = new User();
        user.setSustainabilityPreferences(merged);
        assertEquals("ta", EmailLocalizer.extractLanguage(user));

        user.setSustainabilityPreferences("not-json");
        assertEquals("en", EmailLocalizer.extractLanguage(user));
    }
}
