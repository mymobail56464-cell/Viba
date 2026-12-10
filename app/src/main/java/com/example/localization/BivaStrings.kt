package com.example.localization

import com.example.data.model.AppLanguage
import java.security.MessageDigest
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CountryCode(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val flag: String,
    val minDigits: Int,
    val maxDigits: Int
)

object InternationalSupport {
    val countries: List<CountryCode> = listOf(
        CountryCode("BD", "Bangladesh", "+880", "🇧🇩", 9, 10),
        CountryCode("SA", "Saudi Arabia", "+966", "🇸🇦", 9, 9),
        CountryCode("US", "United States", "+1", "🇺🇸", 10, 10),
        CountryCode("GB", "United Kingdom", "+44", "🇬🇧", 10, 10),
        CountryCode("IN", "India", "+91", "🇮🇳", 10, 10),
        CountryCode("AE", "United Arab Emirates", "+971", "🇦🇪", 9, 9),
        CountryCode("MY", "Malaysia", "+60", "🇲🇾", 9, 10),
        CountryCode("SG", "Singapore", "+65", "🇸🇬", 8, 8),
        CountryCode("CA", "Canada", "+1", "🇨🇦", 10, 10),
        CountryCode("DE", "Germany", "+49", "🇩🇪", 10, 12),
        CountryCode("QA", "Qatar", "+974", "🇶🇦", 8, 8),
        CountryCode("KW", "Kuwait", "+965", "🇰🇼", 8, 8),
        CountryCode("OM", "Oman", "+968", "🇴🇲", 8, 8),
        CountryCode("JP", "Japan", "+81", "🇯🇵", 10, 10),
        CountryCode("AU", "Australia", "+61", "🇦🇺", 9, 9)
    )

    fun normalizeToE164(country: CountryCode, rawInput: String): String? {
        val digitsOnly = rawInput.filter { it.isDigit() }
        val trimmed = if (digitsOnly.startsWith("0") && country.isoCode != "US" && country.isoCode != "CA") {
            digitsOnly.dropWhile { it == '0' }
        } else {
            digitsOnly
        }
        val dialDigits = country.dialCode.removePrefix("+")
        val localDigits = if (trimmed.startsWith(dialDigits) && trimmed.length > country.maxDigits) {
            trimmed.removePrefix(dialDigits)
        } else {
            trimmed
        }
        if (localDigits.length !in country.minDigits..country.maxDigits) return null
        return "${country.dialCode}$localDigits"
    }

    fun normalizeArbitraryE164(raw: String): String? {
        val cleaned = raw.trim().replace(" ", "").replace("-", "")
        if (!cleaned.startsWith("+")) return null
        val digits = cleaned.drop(1)
        if (digits.length !in 7..15 || !digits.all { it.isDigit() }) return null
        return "+$digits"
    }

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun parseIsoTimestampMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val normalized = iso.trim()
            .replace(Regex("\\.(\\d{3})\\d+"), ".$1")
            .replace(Regex("\\+00:00$"), "Z")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ssZ"
        )
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = fmt.parse(normalized)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun formatTimestamp(epochMillis: Long?, language: AppLanguage): String {
        if (epochMillis == null || epochMillis <= 0L) return ""
        val date = Date(epochMillis)
        val locale = if (language == AppLanguage.BENGALI) Locale("bn", "BD") else Locale.getDefault()
        return DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(date)
    }

    fun formatDateTime(epochMillis: Long?, language: AppLanguage): String {
        val date = if (epochMillis != null && epochMillis > 0L) Date(epochMillis) else Date()
        val locale = if (language == AppLanguage.BENGALI) Locale("bn", "BD") else Locale.getDefault()
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(date)
    }
}

data class BivaStrings(
    val appName: String,
    val tagline: String,
    val createdByFounder: String,
    val founderLabel: String,
    val homeTab: String,
    val chatsTab: String,
    val callsTab: String,
    val contactsTab: String,
    val profileTab: String,
    val signInGoogle: String,
    val signInPhone: String,
    val sendOtp: String,
    val verifyOtp: String,
    val enterPhoneHint: String,
    val enterOtpHint: String,
    val selectCountry: String,
    val recoverAccount: String,
    val searchHint: String,
    val storiesTitle: String,
    val addStory: String,
    val activeContacts: String,
    val recommendedCreators: String,
    val videoFeed: String,
    val follow: String,
    val following: String,
    val message: String,
    val voiceCall: String,
    val videoCall: String,
    val lowDataMode: String,
    val lowDataModeDesc: String,
    val settingsTitle: String,
    val languageLabel: String,
    val themeLabel: String,
    val linkedPhonesLabel: String,
    val linkedGmailLabel: String,
    val privacyLabel: String,
    val securityLabel: String,
    val notificationsLabel: String,
    val blockedUsersLabel: String,
    val contactDeveloperLabel: String,
    val aboutLabel: String,
    val logoutLabel: String,
    val deleteAccountLabel: String,
    val typeMessageHint: String,
    val noMessagesYet: String,
    val connectingCall: String,
    val incomingCall: String,
    val acceptCall: String,
    val declineCall: String,
    val audioOnlyFallback: String,
    val retry: String
)

object BivaLocalization {
    private val english = BivaStrings(
        appName = "Biva Connect",
        tagline = "Reliable global messaging, HD & low-data calls, and creator stories.",
        createdByFounder = "Created by Robin Bro 69",
        founderLabel = "Founder",
        homeTab = "Home",
        chatsTab = "Chats",
        callsTab = "Calls",
        contactsTab = "Contacts",
        profileTab = "Profile",
        signInGoogle = "Continue with Google",
        signInPhone = "Continue with Phone",
        sendOtp = "Send OTP Code",
        verifyOtp = "Verify & Continue",
        enterPhoneHint = "Phone number",
        enterOtpHint = "6-digit OTP code",
        selectCountry = "Select Country",
        recoverAccount = "Recover Existing Account",
        searchHint = "Search @bivaId or name...",
        storiesTitle = "Stories",
        addStory = "Your Story",
        activeContacts = "Recently Active",
        recommendedCreators = "Recommended Creators",
        videoFeed = "Community Feed",
        follow = "Follow",
        following = "Following",
        message = "Message",
        voiceCall = "Voice Call",
        videoCall = "Video Call",
        lowDataMode = "Low Data Mode",
        lowDataModeDesc = "Audio-first calls, compressed uploads, minimal background sync",
        settingsTitle = "Settings",
        languageLabel = "Language",
        themeLabel = "Appearance",
        linkedPhonesLabel = "Linked Phone Numbers",
        linkedGmailLabel = "Linked Gmail & Recovery",
        privacyLabel = "Privacy & Read Receipts",
        securityLabel = "Account Security",
        notificationsLabel = "Notification Preferences",
        blockedUsersLabel = "Blocked Users",
        contactDeveloperLabel = "Contact Developer",
        aboutLabel = "About Biva Connect",
        logoutLabel = "Log Out",
        deleteAccountLabel = "Delete Account",
        typeMessageHint = "Write a message...",
        noMessagesYet = "Start a secure conversation",
        connectingCall = "Connecting encrypted WebRTC...",
        incomingCall = "Incoming Call",
        acceptCall = "Accept",
        declineCall = "Decline",
        audioOnlyFallback = "Switch to Audio-Only",
        retry = "Retry"
    )

    private val bengali = BivaStrings(
        appName = "Biva Connect",
        tagline = "নির্ভরযোগ্য গ্লোবাল মেসেজিং, এইচডি ও লো-ডেটা কল এবং স্টোরি।",
        createdByFounder = "Created by Robin Bro 69",
        founderLabel = "প্রতিষ্ঠাতা",
        homeTab = "হোম",
        chatsTab = "চ্যাট",
        callsTab = "কল",
        contactsTab = "যোগাযোগ",
        profileTab = "প্রোফাইল",
        signInGoogle = "Google দিয়ে চালিয়ে যান",
        signInPhone = "ফোন নম্বর দিয়ে চালিয়ে যান",
        sendOtp = "OTP কোড পাঠান",
        verifyOtp = "যাচাই করুন",
        enterPhoneHint = "ফোন নম্বর",
        enterOtpHint = "৬-সংখ্যার OTP কোড",
        selectCountry = "দেশ নির্বাচন করুন",
        recoverAccount = "অ্যাকাউন্ট পুনরুদ্ধার করুন",
        searchHint = "@bivaId বা নাম খুঁজুন...",
        storiesTitle = "স্টোরি",
        addStory = "আপনার স্টোরি",
        activeContacts = "সম্প্রতি সক্রিয়",
        recommendedCreators = "জনপ্রিয় ক্রিয়েটর",
        videoFeed = "ভিডিও ও ছবি ফিড",
        follow = "ফলো করুন",
        following = "ফলোয়িং",
        message = "মেসেজ",
        voiceCall = "ভয়েস কল",
        videoCall = "ভিডিও কল",
        lowDataMode = "লো ডেটা মোড",
        lowDataModeDesc = "দুর্বল নেটওয়ার্কে অডিও-ফার্স্ট কল ও কম ডেটা ব্যবহার",
        settingsTitle = "সেটিংস",
        languageLabel = "ভাষা",
        themeLabel = "থিম",
        linkedPhonesLabel = "সংযুক্ত ফোন নম্বরসমূহ",
        linkedGmailLabel = "সংযুক্ত Gmail ও রিকভারি",
        privacyLabel = "গোপনীয়তা ও রিড রিসিপ্ট",
        securityLabel = "অ্যাকাউন্ট নিরাপত্তা",
        notificationsLabel = "নোটিফিকেশন পছন্দ",
        blockedUsersLabel = "ব্লক করা ব্যবহারকারী",
        contactDeveloperLabel = "ডেভেলপারের সাথে যোগাযোগ",
        aboutLabel = "Biva Connect সম্পর্কে",
        logoutLabel = "লগ আউট",
        deleteAccountLabel = "অ্যাকাউন্ট মুছুন",
        typeMessageHint = "মেসেজ লিখুন...",
        noMessagesYet = "নিরাপদ কথোপকথন শুরু করুন",
        connectingCall = "এনক্রিপ্টেড WebRTC সংযোগ হচ্ছে...",
        incomingCall = "ইনকামিং কল",
        acceptCall = "গ্রহণ করুন",
        declineCall = "প্রত্যাখ্যান",
        audioOnlyFallback = "শুধু অডিও মোড",
        retry = "আবার চেষ্টা করুন"
    )

    fun forLanguage(language: AppLanguage): BivaStrings =
        if (language == AppLanguage.BENGALI) bengali else english
}
