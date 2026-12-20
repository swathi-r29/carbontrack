package com.carbontrack.backend.service;

import com.carbontrack.backend.entity.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Provides localized email copy and user language resolution for all 9 languages
 * supported by the CarbonTrack frontend (en, ta, hi, es, fr, de, ar, zh, ja).
 */
public final class EmailLocalizer {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> SUPPORTED = Set.of("en", "ta", "hi", "es", "fr", "de", "ar", "zh", "ja");

    private EmailLocalizer() {}

    public record EmailCopy(
            String suggestionLabel,
            String footer,
            String openDashboard,
            String viewRecommendations,
            String resetPasswordBtn,
            String welcomeSubject,
            String welcomeTitle,
            String welcomeHeading,
            String welcomeBody,
            String welcomeTip,
            String activitySubject,
            String activityTitle,
            String activityHeading,
            String activityDefaultTip,
            String suggestionsSubject,
            String suggestionsTitle,
            String suggestionsHeading,
            String suggestionsSummary,
            String suggestionsEmptyTip,
            String resetSubject,
            String resetTitle,
            String resetHeading,
            String resetBody,
            String resetTip,
            String alertSubjectPrefix,
            String alertDefaultTip,
            String testSubject,
            String testBody,
            String testTip,
            String dailyReminderSubject,
            String dailyReminderBody,
            String weeklyBudgetSubject,
            String weeklyBudgetBody,
            String challengeSubject,
            String challengeBody,
            String badgeSubject,
            String badgeBody
    ) {}

    private static final Map<String, String> LANGUAGE_NAMES = Map.of(
            "en", "English",
            "ta", "Tamil",
            "hi", "Hindi",
            "es", "Spanish",
            "fr", "French",
            "de", "German",
            "ar", "Arabic",
            "zh", "Simplified Chinese",
            "ja", "Japanese"
    );

    private static final Map<String, EmailCopy> COPY = Map.ofEntries(
            Map.entry("en", new EmailCopy(
                    "Eco Suggestion",
                    "Real-time environmental impact alerts from CarbonTrack",
                    "Open Dashboard",
                    "View Recommendations",
                    "Reset Password",
                    "Welcome to CarbonTrack - Real-Time Eco Alerts Active",
                    "Welcome to CarbonTrack",
                    "Welcome aboard, %s!",
                    "Your real-time carbon footprint alerts, personalized eco suggestions, and goal notifications are now active for this email.",
                    "Quick start: Log your first commute, electricity usage, or meal to unlock your EcoScore and tailored CO2e-reduction tips.",
                    "CarbonTrack - Activity Logged & Eco Tip",
                    "Activity Logged & Eco Tip",
                    "Activity Recorded",
                    "Try swapping one high-carbon trip or meal this week to lower your footprint steadily.",
                    "CarbonTrack - Your Real-Time Sustainability Suggestions",
                    "Personalized Eco Suggestions",
                    "Hi %s, here are your eco tips",
                    "Today's footprint: %.2f kg CO2e | Lifetime footprint: %.2f kg CO2e",
                    "Log daily transport, energy, and food entries to receive tailored AI CO2e-reduction tips.",
                    "CarbonTrack - Password Reset Request",
                    "Password Reset",
                    "Reset Your CarbonTrack Password",
                    "You requested to reset your password. This link expires in 30 minutes.",
                    "If you didn't request this change, you can safely ignore this email.",
                    "CarbonTrack Alert - ",
                    "Tip: Review your goals and recent activity trends on the dashboard to stay under your target.",
                    "CarbonTrack Email Notification Test",
                    "Hello %s, this is a test notification email from CarbonTrack! Your real-time email alert service is active.",
                    "Real-time alerts, activity insights, goal warnings, and eco suggestions are enabled for this inbox.",
                    "Daily Eco Streak Reminder",
                    "Don't forget to log your daily activities on CarbonTrack to keep your green streak alive!",
                    "Weekly Carbon Budget Exceeded",
                    "Your 7-day carbon emissions (%.2f kg CO2e) exceeded the recommended 35 kg budget.",
                    "Challenge Completed: %s",
                    "Challenge Completed! You finished '%s' and earned %d XP on CarbonTrack.",
                    "Badge Unlocked: %s",
                    "Badge Unlocked! You earned the '%s' achievement on CarbonTrack."
            )),
            Map.entry("ta", new EmailCopy(
                    "பசுமை ஆலோசனை",
                    "CarbonTrack நிகழ்நேர சுற்றுச்சூழல் விழிப்பூட்டல்கள்",
                    "டாஷ்போர்டைத் திற",
                    "பரிந்துரைகளைப் பார்க்க",
                    "கடவுச்சொல்லை மீட்டமை",
                    "CarbonTrack-க்கு வரவேற்கிறோம் - நிகழ்நேர பசுமை விழிப்பூட்டல்கள் இயக்கப்பட்டுள்ளன",
                    "CarbonTrack-க்கு வரவேற்கிறோம்",
                    "வரவேற்கிறோம், %s!",
                    "உங்கள் நிகழ்நேர கார்பன் தடய விழிப்பூட்டல்கள், தனிப்பயன் பசுமை ஆலோசனைகள் மற்றும் இலக்கு அறிவிப்புகள் இப்போது இந்த மின்னஞ்சலில் இயக்கப்பட்டுள்ளன.",
                    "தொடக்கம்: உங்கள் EcoScore மற்றும் CO2e குறைப்பு ஆலோசனைகளைப் பெற முதல் பயணம், மின்சாரம் அல்லது உணவுப் பதிவைச் சேர்க்கவும்.",
                    "CarbonTrack - செயல்பாடு பதிவு செய்யப்பட்டது & பசுமை ஆலோசனை",
                    "செயல்பாடு பதிவு & பசுமை ஆலோசனை",
                    "செயல்பாடு பதிவு செய்யப்பட்டது",
                    "உங்கள் கார்பன் தடயத்தைக் குறைக்க இந்த வாரம் ஒருமுறை பொதுப் போக்குவரத்து அல்லது தாவர அடிப்படையிலான உணவைத் தேர்ந்தெடுக்கவும்.",
                    "CarbonTrack - உங்கள் நிகழ்நேர நிலைத்தன்மை ஆலோசனைகள்",
                    "தனிப்பயன் பசுமை ஆலோசனைகள்",
                    "வணக்கம் %s, உங்களுக்கான பசுமை ஆலோசனைகள்",
                    "இன்றைய தடயம்: %.2f kg CO2e | மொத்த தடயம்: %.2f kg CO2e",
                    "தனிப்பயன் AI CO2e குறைப்பு ஆலோசனைகளைப் பெற தினமும் போக்குவரத்து, மின்சாரம் மற்றும் உணவுப் பதிவுகளைச் சேர்க்கவும்.",
                    "CarbonTrack - கடவுச்சொல் மீட்டமைப்பு கோரிக்கை",
                    "கடவுச்சொல் மீட்டமைப்பு",
                    "உங்கள் CarbonTrack கடவுச்சொல்லை மீட்டமைக்கவும்",
                    "கடவுச்சொல்லை மீட்டமைக்க நீங்கள் கோரியுள்ளீர்கள். இந்த இணைப்பு 30 நிமிடங்களில் காலாவதியாகும்.",
                    "இந்த மாற்றத்தை நீங்கள் கோரவில்லை என்றால், இந்த மின்னஞ்சலைப் புறக்கணிக்கவும்.",
                    "CarbonTrack அறிவிப்பு - ",
                    "ஆலோசனை: உங்கள் இலக்கிற்குள் இருக்க டாஷ்போர்டில் இலக்குகள் மற்றும் சமீபத்திய பதிவுகளைப் பார்க்கவும்.",
                    "CarbonTrack மின்னஞ்சல் அறிவிப்பு சோதனை",
                    "வணக்கம் %s, இது CarbonTrack-இன் சோதனை அறிவிப்பு மின்னஞ்சல்! உங்கள் நிகழ்நேர மின்னஞ்சல் சேவை செயலில் உள்ளது.",
                    "நிகழ்நேர விழிப்பூட்டல்கள், செயல்பாட்டுத் தகவல்கள், இலக்கு எச்சரிக்கைகள் மற்றும் பசுமை ஆலோசனைகள் இயக்கப்பட்டுள்ளன.",
                    "தினசரி பசுமை தொடர் நினைவூட்டல்",
                    "உங்கள் பசுமைத் தொடரைத் தக்கவைக்க இன்று CarbonTrack-இல் உங்கள் செயல்பாடுகளைப் பதிவு செய்ய மறக்காதீர்கள்!",
                    "வாராந்திர கார்பன் வரம்பு மீறப்பட்டது",
                    "உங்கள் 7-நாள் கார்பன் வெளியேற்றம் (%.2f kg CO2e) பரிந்துரைக்கப்பட்ட 35 kg வரம்பை மீறியுள்ளது.",
                    "சவால் முடிந்தது: %s",
                    "சவால் முடிந்தது! '%s' சவாலை முடித்து CarbonTrack-இல் %d XP பெற்றுள்ளீர்கள்.",
                    "பதக்கம் கிடைத்தது: %s",
                    "பதக்கம் கிடைத்தது! CarbonTrack-இல் '%s' சாதனையைப் பெற்றுள்ளீர்கள்."
            )),
            Map.entry("hi", new EmailCopy(
                    "इको सुझाव",
                    "CarbonTrack रीयल-टाइम पर्यावरण अलर्ट",
                    "डैशबोर्ड खोलें",
                    "सुझाव देखें",
                    "पासवर्ड रीसेट करें",
                    "CarbonTrack में आपका स्वागत है - रीयल-टाइम इको अलर्ट सक्रिय हैं",
                    "CarbonTrack में आपका स्वागत है",
                    "स्वागत है, %s!",
                    "आपके रीयल-टाइम कार्बन फुटप्रिंट अलर्ट, व्यक्तिगत इको सुझाव और लक्ष्य सूचनाएं अब इस ईमेल पर सक्रिय हैं।",
                    "त्वरित शुरुआत: अपना EcoScore और CO2e घटाने के सुझाव पाने के लिए अपनी पहली यात्रा, बिजली उपयोग या भोजन लॉग करें।",
                    "CarbonTrack - गतिविधि लॉग हुई और इको सुझाव",
                    "गतिविधि लॉग और इको सुझाव",
                    "गतिविधि दर्ज हुई",
                    "अपना कार्बन फुटप्रिंट घटाने के लिए इस सप्ताह एक बार सार्वजनिक परिवहन या शाकाहारी भोजन चुनने का प्रयास करें।",
                    "CarbonTrack - आपके रीयल-टाइम सस्टेनेबिलिटी सुझाव",
                    "व्यक्तिगत इको सुझाव",
                    "नमस्ते %s, यहाँ आपके इको सुझाव हैं",
                    "आज का फुटप्रिंट: %.2f kg CO2e | कुल फुटप्रिंट: %.2f kg CO2e",
                    "व्यक्तिगत AI CO2e-कटौती सुझाव पाने के लिए रोज़ाना परिवहन, ऊर्जा और भोजन की प्रविष्टियाँ लॉग करें।",
                    "CarbonTrack - पासवर्ड रीसेट अनुरोध",
                    "पासवर्ड रीसेट",
                    "अपना CarbonTrack पासवर्ड रीसेट करें",
                    "आपने अपना पासवर्ड रीसेट करने का अनुरोध किया है। यह लिंक 30 मिनट में समाप्त हो जाएगा।",
                    "यदि आपने यह अनुरोध नहीं किया है, तो आप इस ईमेल को अनदेखा कर सकते हैं।",
                    "CarbonTrack अलर्ट - ",
                    "सुझाव: अपने लक्ष्य के भीतर रहने के लिए डैशबोर्ड पर अपने लक्ष्य और हालिया गतिविधि रुझान देखें।",
                    "CarbonTrack ईमेल सूचना परीक्षण",
                    "नमस्ते %s, यह CarbonTrack से एक परीक्षण ईमेल है! आपकी रीयल-टाइम ईमेल अलर्ट सेवा सक्रिय है।",
                    "इस इनबॉक्स के लिए रीयल-टाइम अलर्ट, गतिविधि जानकारी, लक्ष्य चेतावनियाँ और इको सुझाव सक्रिय हैं।",
                    "दैनिक इको स्ट्रीक रिमाइंडर",
                    "अपनी ग्रीन स्ट्रीक बनाए रखने के लिए आज CarbonTrack पर अपनी गतिविधियाँ लॉग करना न भूलें!",
                    "साप्ताहिक कार्बन बजट पार हुआ",
                    "आपका 7-दिन का कार्बन उत्सर्जन (%.2f kg CO2e) अनुशंसित 35 kg बजट से अधिक हो गया है।",
                    "चुनौती पूर्ण हुई: %s",
                    "बधाई हो! आपने '%s' चुनौती पूरी की और CarbonTrack पर %d XP अर्जित किए।",
                    "बैज अनलॉक हुआ: %s",
                    "बैज अनलॉक हुआ! आपने CarbonTrack पर '%s' उपलब्धि हासिल की।"
            )),
            Map.entry("es", new EmailCopy(
                    "Sugerencia Eco",
                    "Alertas de impacto ambiental en tiempo real de CarbonTrack",
                    "Abrir panel",
                    "Ver recomendaciones",
                    "Restablecer contraseña",
                    "Bienvenido a CarbonTrack - Alertas eco en tiempo real activas",
                    "Bienvenido a CarbonTrack",
                    "¡Bienvenido, %s!",
                    "Tus alertas de huella de carbono en tiempo real, sugerencias ecológicas personalizadas y avisos de metas ya están activos.",
                    "Inicio rápido: registra tu primer viaje, consumo eléctrico o comida para obtener tu EcoScore y consejos personalizados.",
                    "CarbonTrack - Actividad registrada y consejo eco",
                    "Actividad registrada y consejo eco",
                    "Actividad registrada",
                    "Intenta cambiar un viaje o comida de alto carbono esta semana para reducir tu huella de forma constante.",
                    "CarbonTrack - Tus sugerencias de sostenibilidad en tiempo real",
                    "Sugerencias ecológicas personalizadas",
                    "Hola %s, aquí tienes tus consejos eco",
                    "Huella de hoy: %.2f kg CO2e | Huella total: %.2f kg CO2e",
                    "Registra diariamente transporte, energía y alimentación para recibir consejos personalizados con IA.",
                    "CarbonTrack - Solicitud para restablecer contraseña",
                    "Restablecer contraseña",
                    "Restablece tu contraseña de CarbonTrack",
                    "Solicitaste restablecer tu contraseña. Este enlace caduca en 30 minutos.",
                    "Si no solicitaste este cambio, puedes ignorar este correo.",
                    "Alerta CarbonTrack - ",
                    "Consejo: revisa tus metas y tendencias recientes en el panel para mantenerte bajo tu objetivo.",
                    "Prueba de notificación por correo de CarbonTrack",
                    "Hola %s, este es un correo de prueba de CarbonTrack. Tu servicio de alertas en tiempo real está activo.",
                    "Las alertas en tiempo real, análisis de actividad, avisos de metas y consejos eco están activados.",
                    "Recordatorio diario de racha eco",
                    "¡No olvides registrar tus actividades hoy en CarbonTrack para mantener tu racha verde!",
                    "Presupuesto semanal de carbono superado",
                    "Tus emisiones de los últimos 7 días (%.2f kg CO2e) superaron el presupuesto recomendado de 35 kg.",
                    "Desafío completado: %s",
                    "¡Desafío completado! Terminaste '%s' y ganaste %d XP en CarbonTrack.",
                    "Insignia desbloqueada: %s",
                    "¡Insignia desbloqueada! Obtuviste el logro '%s' en CarbonTrack."
            )),
            Map.entry("fr", new EmailCopy(
                    "Conseil Éco",
                    "Alertes environnementales en temps réel de CarbonTrack",
                    "Ouvrir le tableau de bord",
                    "Voir les recommandations",
                    "Réinitialiser le mot de passe",
                    "Bienvenue sur CarbonTrack - Alertes éco en temps réel actives",
                    "Bienvenue sur CarbonTrack",
                    "Bienvenue, %s !",
                    "Vos alertes d'empreinte carbone en temps réel, conseils éco personnalisés et rappels d'objectifs sont désormais actifs.",
                    "Démarrage rapide : enregistrez votre premier trajet, consommation électrique ou repas pour débloquer votre EcoScore.",
                    "CarbonTrack - Activité enregistrée et conseil éco",
                    "Activité enregistrée et conseil éco",
                    "Activité enregistrée",
                    "Essayez de remplacer un trajet ou repas à forte émission cette semaine pour réduire durablement votre empreinte.",
                    "CarbonTrack - Vos conseils de durabilité en temps réel",
                    "Conseils écologiques personnalisés",
                    "Bonjour %s, voici vos conseils éco",
                    "Empreinte du jour : %.2f kg CO2e | Empreinte totale : %.2f kg CO2e",
                    "Enregistrez chaque jour vos transports, énergies et repas pour recevoir des conseils IA personnalisés.",
                    "CarbonTrack - Réinitialisation du mot de passe",
                    "Réinitialisation du mot de passe",
                    "Réinitialisez votre mot de passe CarbonTrack",
                    "Vous avez demandé la réinitialisation de votre mot de passe. Ce lien expire dans 30 minutes.",
                    "Si vous n'êtes pas à l'origine de cette demande, vous pouvez ignorer cet e-mail.",
                    "Alerte CarbonTrack - ",
                    "Conseil : consultez vos objectifs et tendances sur le tableau de bord pour rester sous votre cible.",
                    "Test de notification e-mail CarbonTrack",
                    "Bonjour %s, ceci est un e-mail de test CarbonTrack ! Votre service d'alertes en temps réel est actif.",
                    "Les alertes en temps réel, suivis d'activité, rappels d'objectifs et conseils éco sont activés.",
                    "Rappel quotidien de série écologique",
                    "N'oubliez pas d'enregistrer vos activités aujourd'hui sur CarbonTrack pour maintenir votre série verte !",
                    "Budget carbone hebdomadaire dépassé",
                    "Vos émissions sur 7 jours (%.2f kg CO2e) dépassent le budget recommandé de 35 kg.",
                    "Défi terminé : %s",
                    "Défi terminé ! Vous avez réussi '%s' et gagné %d XP sur CarbonTrack.",
                    "Badge débloqué : %s",
                    "Badge débloqué ! Vous avez obtenu le succès '%s' sur CarbonTrack."
            )),
            Map.entry("de", new EmailCopy(
                    "Öko-Tipp",
                    "Echtzeit-Umweltwarnungen von CarbonTrack",
                    "Dashboard öffnen",
                    "Empfehlungen ansehen",
                    "Passwort zurücksetzen",
                    "Willkommen bei CarbonTrack - Echtzeit-Öko-Alerts aktiv",
                    "Willkommen bei CarbonTrack",
                    "Willkommen, %s!",
                    "Ihre Echtzeit-CO2-Warnungen, personalisierten Öko-Tipps und Zielbenachrichtigungen sind jetzt aktiv.",
                    "Schnellstart: Erfassen Sie Ihre erste Fahrt, Ihren Stromverbrauch oder eine Mahlzeit für Ihren EcoScore.",
                    "CarbonTrack - Aktivität erfasst & Öko-Tipp",
                    "Aktivität erfasst & Öko-Tipp",
                    "Aktivität gespeichert",
                    "Ersetzen Sie diese Woche eine emissionsreiche Fahrt oder Mahlzeit, um Ihren Fußabdruck stetig zu senken.",
                    "CarbonTrack - Ihre Echtzeit-Nachhaltigkeitstipps",
                    "Personalisierte Öko-Tipps",
                    "Hallo %s, hier sind Ihre Öko-Tipps",
                    "Heutiger Fußabdruck: %.2f kg CO2e | Gesamt: %.2f kg CO2e",
                    "Erfassen Sie täglich Mobilität, Energie und Ernährung für maßgeschneiderte KI-Tipps.",
                    "CarbonTrack - Passwort zurücksetzen",
                    "Passwort zurücksetzen",
                    "Setzen Sie Ihr CarbonTrack-Passwort zurück",
                    "Sie haben das Zurücksetzen Ihres Passworts angefordert. Dieser Link läuft in 30 Minuten ab.",
                    "Wenn Sie diese Änderung nicht angefordert haben, können Sie diese E-Mail ignorieren.",
                    "CarbonTrack Warnung - ",
                    "Tipp: Prüfen Sie Ihre Ziele und Trends im Dashboard, um unter Ihrem Zielwert zu bleiben.",
                    "CarbonTrack E-Mail-Benachrichtigungstest",
                    "Hallo %s, dies ist eine Test-E-Mail von CarbonTrack! Ihr Echtzeit-Benachrichtigungsdienst ist aktiv.",
                    "Echtzeit-Alerts, Aktivitätstipps, Zielwarnungen und Öko-Empfehlungen sind aktiviert.",
                    "Tägliche Öko-Streak-Erinnerung",
                    "Vergessen Sie nicht, heute Ihre Aktivitäten in CarbonTrack einzutragen!",
                    "Wöchentliches CO2-Budget überschritten",
                    "Ihre 7-Tage-Emissionen (%.2f kg CO2e) haben das empfohlene Budget von 35 kg überschritten.",
                    "Challenge abgeschlossen: %s",
                    "Challenge abgeschlossen! Sie haben '%s' beendet und %d XP erhalten.",
                    "Abzeichen freigeschaltet: %s",
                    "Abzeichen freigeschaltet! Sie haben '%s' auf CarbonTrack erreicht."
            )),
            Map.entry("ar", new EmailCopy(
                    "نصيحة بيئية",
                    "تنبيهات الأثر البيئي الفورية من CarbonTrack",
                    "فتح لوحة التحكم",
                    "عرض التوصيات",
                    "إعادة تعيين كلمة المرور",
                    "مرحبًا بك في CarbonTrack - التنبيهات البيئية الفورية مفعلة",
                    "مرحبًا بك في CarbonTrack",
                    "أهلاً بك، %s!",
                    "تم تفعيل تنبيهات البصمة الكربونية الفورية والاقتراحات البيئية المخصصة وإشعارات الأهداف لهذا البريد.",
                    "بداية سريعة: سجّل أول رحلة أو استهلاك كهرباء أو وجبة للحصول على EcoScore ونصائح مخصصة.",
                    "CarbonTrack - تم تسجيل النشاط ونصيحة بيئية",
                    "تم تسجيل النشاط",
                    "تم حفظ النشاط",
                    "حاول استبدال رحلة أو وجبة عالية الانبعاثات هذا الأسبوع لخفض بصمتك الكربونية باستمرار.",
                    "CarbonTrack - اقتراحات الاستدامة الفورية الخاصة بك",
                    "اقتراحات بيئية مخصصة",
                    "مرحبًا %s، إليك نصائحك البيئية",
                    "بصمة اليوم: %.2f kg CO2e | الإجمالي: %.2f kg CO2e",
                    "سجّل أنشطة النقل والطاقة والطعام يوميًا للحصول على نصائح ذكاء اصطناعي مخصصة.",
                    "CarbonTrack - طلب إعادة تعيين كلمة المرور",
                    "إعادة تعيين كلمة المرور",
                    "إعادة تعيين كلمة مرور CarbonTrack",
                    "لقد طلبت إعادة تعيين كلمة المرور. تنتهي صلاحية هذا الرابط خلال 30 دقيقة.",
                    "إذا لم تطلب هذا التغيير، يمكنك تجاهل هذا البريد بأمان.",
                    "تنبيه CarbonTrack - ",
                    "نصيحة: راجع أهدافك واتجاهات أنشطتك الأخيرة في لوحة التحكم للبقاء ضمن الحد المستهدف.",
                    "اختبار إشعارات البريد الإلكتروني من CarbonTrack",
                    "مرحبًا %s، هذا بريد اختباري من CarbonTrack! خدمة التنبيهات الفورية تعمل بنجاح.",
                    "التنبيهات الفورية ونصائح الأنشطة وتحذيرات الأهداف مفعّلة لهذا البريد.",
                    "تذكير يومي بالسلسلة الخضراء",
                    "لا تنسَ تسجيل أنشطتك اليوم على CarbonTrack للحفاظ على سلسلتك البيئية!",
                    "تم تجاوز ميزانية الكربون الأسبوعية",
                    "تجاوزت انبعاثاتك خلال 7 أيام (%.2f kg CO2e) الميزانية الموصى بها البالغة 35 kg.",
                    "تم إكمال التحدي: %s",
                    "مبروك! أكملت التحدي '%s' وكسبت %d XP على CarbonTrack.",
                    "تم فتح شارة: %s",
                    "تم فتح شارة جديدة! حصلت على إنجاز '%s' على CarbonTrack."
            )),
            Map.entry("zh", new EmailCopy(
                    "环保建议",
                    "CarbonTrack 实时环境影响提醒",
                    "打开仪表盘",
                    "查看建议",
                    "重置密码",
                    "欢迎使用 CarbonTrack - 实时环保提醒已开启",
                    "欢迎使用 CarbonTrack",
                    "欢迎您，%s！",
                    "您的实时碳足迹提醒、个性化环保建议和目标通知已为此邮箱开启。",
                    "快速开始：记录您的第一笔出行、用电或饮食，即可解锁 EcoScore 和定制减排建议。",
                    "CarbonTrack - 活动已记录及环保建议",
                    "活动已记录",
                    "记录成功",
                    "本周尝试将一次高碳出行或餐食替换为低碳选择，持续降低碳足迹。",
                    "CarbonTrack - 您的实时可持续发展建议",
                    "个性化环保建议",
                    "您好 %s，这是您的环保建议",
                    "今日碳足迹：%.2f kg CO2e | 累计碳足迹：%.2f kg CO2e",
                    "每天记录出行、能源和饮食，以获取定制 AI 减排建议。",
                    "CarbonTrack - 密码重置请求",
                    "重置密码",
                    "重置您的 CarbonTrack 密码",
                    "您请求重置密码。此链接将在 30 分钟后失效。",
                    "如果这不是您的操作，请忽略此邮件。",
                    "CarbonTrack 提醒 - ",
                    "提示：在仪表盘查看目标和近期趋势，保持在排放目标内。",
                    "CarbonTrack 邮件通知测试",
                    "您好 %s，这是来自 CarbonTrack 的测试邮件！您的实时邮件提醒服务已正常启用。",
                    "此邮箱已开启实时提醒、活动洞察、目标预警和环保建议。",
                    "每日低碳打卡提醒",
                    "别忘了今天在 CarbonTrack 记录您的活动，保持绿色连续打卡！",
                    "已超出每周碳预算",
                    "您近 7 天的碳排放（%.2f kg CO2e）超过了建议的 35 kg 预算。",
                    "挑战已完成：%s",
                    "恭喜！您完成了挑战“%s”，并在 CarbonTrack 获得 %d XP。",
                    "解锁徽章：%s",
                    "解锁新徽章！您在 CarbonTrack 获得了“%s”成就。"
            )),
            Map.entry("ja", new EmailCopy(
                    "エコアドバイス",
                    "CarbonTrack リアルタイム環境アラート",
                    "ダッシュボードを開く",
                    "おすすめを見る",
                    "パスワードを再設定",
                    "CarbonTrack へようこそ - リアルタイムエコ通知が有効です",
                    "CarbonTrack へようこそ",
                    "ようこそ、%s さん！",
                    "リアルタイムのカーボンフットプリント通知、パーソナライズされたエコアドバイス、目標アラートがこのメールで有効になりました。",
                    "クイックスタート：最初の移動、電気使用量、または食事を記録して EcoScore と減排ヒントを確認しましょう。",
                    "CarbonTrack - 活動を記録しました＆エコヒント",
                    "活動記録＆エコヒント",
                    "活動が記録されました",
                    "今週は高排出の移動や食事を1回だけ低炭素の選択に変えてみましょう。",
                    "CarbonTrack - リアルタイム・サステナビリティ提案",
                    "パーソナライズされたエコ提案",
                    "%s さん、本日のエコ提案です",
                    "本日の排出量: %.2f kg CO2e | 累計排出量: %.2f kg CO2e",
                    "毎日の移動・エネルギー・食事を記録して、AIによる個別ヒントを受け取りましょう。",
                    "CarbonTrack - パスワード再設定のリクエスト",
                    "パスワード再設定",
                    "CarbonTrack パスワードの再設定",
                    "パスワードの再設定がリクエストされました。このリンクは30分で期限切れになります。",
                    "お心当たりがない場合は、このメールを無視してください。",
                    "CarbonTrack 通知 - ",
                    "ヒント：ダッシュボードで目標と最近の傾向を確認し、目標内に保ちましょう。",
                    "CarbonTrack メール通知テスト",
                    "%s さん、これは CarbonTrack のテストメールです。リアルタイム通知サービスは正常に稼働しています。",
                    "リアルタイム通知、活動インサイト、目標アラート、エコ提案が有効です。",
                    "毎日のエコ連続記録リマインダー",
                    "緑の連続記録を維持するために、今日も CarbonTrack で活動を記録しましょう！",
                    "週間カーボン予算を超過しました",
                    "過去7日間の排出量（%.2f kg CO2e）が推奨予算の 35 kg を超えました。",
                    "チャレンジ達成: %s",
                    "チャレンジ達成！'%s' を完了し、CarbonTrack で %d XP を獲得しました。",
                    "バッジ獲得: %s",
                    "バッジ獲得！CarbonTrack で '%s' を達成しました。"
            ))
    );

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) return "en";
        String cleaned = raw.trim().toLowerCase(Locale.ROOT);
        int sep = cleaned.indexOf('-');
        if (sep > 0) cleaned = cleaned.substring(0, sep);
        sep = cleaned.indexOf('_');
        if (sep > 0) cleaned = cleaned.substring(0, sep);
        return SUPPORTED.contains(cleaned) ? cleaned : "en";
    }

    public static String languageName(String lang) {
        return LANGUAGE_NAMES.getOrDefault(normalize(lang), "English");
    }

    public static boolean isRtl(String lang) {
        return "ar".equals(normalize(lang));
    }

    public static EmailCopy forLang(String lang) {
        return COPY.getOrDefault(normalize(lang), COPY.get("en"));
    }

    public static String extractLanguage(User user) {
        if (user == null || user.getSustainabilityPreferences() == null || user.getSustainabilityPreferences().isBlank()) {
            return "en";
        }
        try {
            JsonNode node = MAPPER.readTree(user.getSustainabilityPreferences());
            if (node != null && node.has("language")) {
                return normalize(node.get("language").asText("en"));
            }
        } catch (Exception ignored) {
        }
        return "en";
    }

    public static String withLanguage(String existingPrefsJson, String rawLanguage) {
        String lang = normalize(rawLanguage);
        try {
            ObjectNode obj;
            if (existingPrefsJson != null && !existingPrefsJson.isBlank()) {
                JsonNode parsed = MAPPER.readTree(existingPrefsJson);
                obj = (parsed instanceof ObjectNode on) ? on : MAPPER.createObjectNode();
            } else {
                obj = MAPPER.createObjectNode();
            }
            obj.put("language", lang);
            return MAPPER.writeValueAsString(obj);
        } catch (Exception e) {
            return "{\"language\":\"" + lang + "\"}";
        }
    }
}
