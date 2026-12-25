package kr.ivlis.ivlyricsandroid;

import java.util.Map;

final class LyricsToolsTranslationOverrides {
    private LyricsToolsTranslationOverrides() {}

    static void apply(String language, Map<String, String> target) {
        switch (language) {
            case "ko":
                put(target, new String[]{
                        "lyrics.background.override", "이 곡의 배경"
                });
                break;
            case "en":
                put(target, new String[]{
                        "lyrics.background.override", "Background for This Track"
                });
                break;
            case "zh-CN":
                put(target, new String[]{
                        "lyrics.background.override", "此歌曲的背景"
                });
                break;
            case "zh-TW":
                put(target, new String[]{
                        "lyrics.background.override", "此歌曲的背景"
                });
                break;
            case "ja":
                put(target, new String[]{
                        "lyrics.background.override", "この曲の背景"
                });
                break;
            case "hi":
                put(target, new String[]{
                        "lyrics.background.override", "इस ट्रैक का बैकग्राउंड",
                        "lyrics.lrclib_search.title", "LRCLIB गीत खोजें",
                        "lyrics.lrclib_search.desc", "शीर्षक या कलाकार से खोजें",
                        "lyrics.lrclib_search.title_hint", "शीर्षक",
                        "lyrics.lrclib_search.artist_hint", "कलाकार",
                        "lyrics.lrclib_search.field_title", "शीर्षक",
                        "lyrics.lrclib_search.field_artist", "कलाकार",
                        "lyrics.lrclib_search.button", "LRCLIB में खोजें",
                        "lyrics.lrclib_search.ready", "शीर्षक या कलाकार से खोजें",
                        "lyrics.lrclib_search.empty_title", "खोज शब्द दर्ज करें।",
                        "lyrics.lrclib_search.loading", "खोज रहा है…",
                        "lyrics.lrclib_search.no_results", "कोई परिणाम नहीं मिला।",
                        "lyrics.lrclib_search.result_count_format", "%d परिणाम",
                        "lyrics.lrclib_search.selecting", "चुने गए LRCLIB गीत लोड हो रहे हैं...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "गीत खोजने में विफल: %s"
                });
                break;
            case "es":
                put(target, new String[]{
                        "lyrics.background.override", "Fondo de esta canción"
                });
                break;
            case "fr":
                put(target, new String[]{
                        "lyrics.background.override", "Arrière-plan de ce titre"
                });
                break;
            case "ar":
                put(target, new String[]{
                        "lyrics.background.override", "خلفية هذا المسار",
                        "lyrics.lrclib_search.title", "البحث عن كلمات LRCLIB",
                        "lyrics.lrclib_search.desc", "ابحث بالعنوان أو الفنان",
                        "lyrics.lrclib_search.title_hint", "العنوان",
                        "lyrics.lrclib_search.artist_hint", "الفنان",
                        "lyrics.lrclib_search.field_title", "العنوان",
                        "lyrics.lrclib_search.field_artist", "الفنان",
                        "lyrics.lrclib_search.button", "البحث في LRCLIB",
                        "lyrics.lrclib_search.ready", "ابحث بالعنوان أو الفنان",
                        "lyrics.lrclib_search.empty_title", "أدخل عبارة بحث.",
                        "lyrics.lrclib_search.loading", "جار البحث…",
                        "lyrics.lrclib_search.no_results", "لم يتم العثور على نتائج.",
                        "lyrics.lrclib_search.result_count_format", "%d نتيجة",
                        "lyrics.lrclib_search.selecting", "جارٍ تحميل كلمات LRCLIB المحددة...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "فشل البحث عن الكلمات: %s"
                });
                break;
            case "fa":
                put(target, new String[]{
                        "lyrics.background.override", "پس‌زمینه این آهنگ",
                        "lyrics.lrclib_search.title", "جستجوی متن در LRCLIB",
                        "lyrics.lrclib_search.desc", "جستجو بر اساس عنوان یا هنرمند",
                        "lyrics.lrclib_search.title_hint", "عنوان",
                        "lyrics.lrclib_search.artist_hint", "هنرمند",
                        "lyrics.lrclib_search.field_title", "عنوان",
                        "lyrics.lrclib_search.field_artist", "هنرمند",
                        "lyrics.lrclib_search.button", "جستجو در LRCLIB",
                        "lyrics.lrclib_search.ready", "جستجو بر اساس عنوان یا هنرمند",
                        "lyrics.lrclib_search.empty_title", "عبارت جستجو را وارد کنید.",
                        "lyrics.lrclib_search.loading", "در حال جستجو…",
                        "lyrics.lrclib_search.no_results", "نتیجه‌ای پیدا نشد.",
                        "lyrics.lrclib_search.result_count_format", "%d نتیجه",
                        "lyrics.lrclib_search.selecting", "در حال بارگیری متن انتخاب‌شده از LRCLIB...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "جستجوی متن ترانه ناموفق بود: %s"
                });
                break;
            case "de":
                put(target, new String[]{
                        "lyrics.background.override", "Hintergrund für diesen Titel"
                });
                break;
            case "ru":
                put(target, new String[]{
                        "lyrics.background.override", "Фон для этого трека",
                        "lyrics.lrclib_search.title", "Поиск текстов LRCLIB",
                        "lyrics.lrclib_search.desc", "Искать по названию или исполнителю",
                        "lyrics.lrclib_search.title_hint", "Название",
                        "lyrics.lrclib_search.artist_hint", "Исполнитель",
                        "lyrics.lrclib_search.field_title", "Название",
                        "lyrics.lrclib_search.field_artist", "Исполнитель",
                        "lyrics.lrclib_search.button", "Поиск в LRCLIB",
                        "lyrics.lrclib_search.ready", "Искать по названию или исполнителю",
                        "lyrics.lrclib_search.empty_title", "Введите запрос для поиска.",
                        "lyrics.lrclib_search.loading", "Поиск…",
                        "lyrics.lrclib_search.no_results", "Результаты не найдены.",
                        "lyrics.lrclib_search.result_count_format", "%d результатов",
                        "lyrics.lrclib_search.selecting", "Загрузка выбранного текста LRCLIB...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "Не удалось найти тексты: %s"
                });
                break;
            case "sv":
                put(target, new String[]{
                        "lyrics.background.override", "Bakgrund för detta spår",
                        "lyrics.lrclib_search.title", "Sök LRCLIB-texter",
                        "lyrics.lrclib_search.desc", "Sök efter titel eller artist",
                        "lyrics.lrclib_search.title_hint", "Titel",
                        "lyrics.lrclib_search.artist_hint", "Artist",
                        "lyrics.lrclib_search.field_title", "Titel",
                        "lyrics.lrclib_search.field_artist", "Artist",
                        "lyrics.lrclib_search.button", "Sök i LRCLIB",
                        "lyrics.lrclib_search.ready", "Sök efter titel eller artist",
                        "lyrics.lrclib_search.empty_title", "Ange en sökfråga.",
                        "lyrics.lrclib_search.loading", "Söker…",
                        "lyrics.lrclib_search.no_results", "Inga resultat hittades.",
                        "lyrics.lrclib_search.result_count_format", "%d resultat",
                        "lyrics.lrclib_search.selecting", "Läser in vald LRCLIB-text...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "Det gick inte att söka efter texter: %s"
                });
                break;
            case "pt":
                put(target, new String[]{
                        "lyrics.background.override", "Fundo desta faixa"
                });
                break;
            case "bn":
                put(target, new String[]{
                        "lyrics.background.override", "এই গানের ব্যাকগ্রাউন্ড",
                        "lyrics.lrclib_search.title", "LRCLIB লিরিক্স খুঁজুন",
                        "lyrics.lrclib_search.desc", "শিরোনাম বা শিল্পী দিয়ে খুঁজুন",
                        "lyrics.lrclib_search.title_hint", "শিরোনাম",
                        "lyrics.lrclib_search.artist_hint", "শিল্পী",
                        "lyrics.lrclib_search.field_title", "শিরোনাম",
                        "lyrics.lrclib_search.field_artist", "শিল্পী",
                        "lyrics.lrclib_search.button", "LRCLIB-এ খুঁজুন",
                        "lyrics.lrclib_search.ready", "শিরোনাম বা শিল্পী দিয়ে খুঁজুন",
                        "lyrics.lrclib_search.empty_title", "অনুসন্ধান শব্দ লিখুন।",
                        "lyrics.lrclib_search.loading", "খোঁজা হচ্ছে…",
                        "lyrics.lrclib_search.no_results", "কোনো ফলাফল পাওয়া যায়নি।",
                        "lyrics.lrclib_search.result_count_format", "%dটি ফলাফল",
                        "lyrics.lrclib_search.selecting", "নির্বাচিত LRCLIB লিরিক্স লোড হচ্ছে...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "লিরিক্স খুঁজতে ব্যর্থ হয়েছে: %s"
                });
                break;
            case "it":
                put(target, new String[]{
                        "lyrics.background.override", "Sfondo per questo brano",
                        "lyrics.lrclib_search.title", "Cerca testi LRCLIB",
                        "lyrics.lrclib_search.desc", "Cerca per titolo o artista",
                        "lyrics.lrclib_search.title_hint", "Titolo",
                        "lyrics.lrclib_search.artist_hint", "Artista",
                        "lyrics.lrclib_search.field_title", "Titolo",
                        "lyrics.lrclib_search.field_artist", "Artista",
                        "lyrics.lrclib_search.button", "Cerca in LRCLIB",
                        "lyrics.lrclib_search.ready", "Cerca per titolo o artista",
                        "lyrics.lrclib_search.empty_title", "Inserisci una ricerca.",
                        "lyrics.lrclib_search.loading", "Ricerca…",
                        "lyrics.lrclib_search.no_results", "Nessun risultato trovato.",
                        "lyrics.lrclib_search.result_count_format", "%d risultati",
                        "lyrics.lrclib_search.selecting", "Caricamento del testo LRCLIB selezionato...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "Ricerca testi non riuscita: %s"
                });
                break;
            case "th":
                put(target, new String[]{
                        "lyrics.background.override", "พื้นหลังของเพลงนี้",
                        "lyrics.lrclib_search.title", "ค้นหาเนื้อเพลง LRCLIB",
                        "lyrics.lrclib_search.desc", "ค้นหาด้วยชื่อเพลงหรือศิลปิน",
                        "lyrics.lrclib_search.title_hint", "ชื่อเพลง",
                        "lyrics.lrclib_search.artist_hint", "ศิลปิน",
                        "lyrics.lrclib_search.field_title", "ชื่อเพลง",
                        "lyrics.lrclib_search.field_artist", "ศิลปิน",
                        "lyrics.lrclib_search.button", "ค้นหาใน LRCLIB",
                        "lyrics.lrclib_search.ready", "ค้นหาด้วยชื่อเพลงหรือศิลปิน",
                        "lyrics.lrclib_search.empty_title", "ป้อนคำค้นหา",
                        "lyrics.lrclib_search.loading", "กำลังค้นหา…",
                        "lyrics.lrclib_search.no_results", "ไม่พบผลลัพธ์",
                        "lyrics.lrclib_search.result_count_format", "%d ผลลัพธ์",
                        "lyrics.lrclib_search.selecting", "กำลังโหลดเนื้อเพลง LRCLIB ที่เลือก...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "ค้นหาเนื้อเพลงไม่สำเร็จ: %s"
                });
                break;
            case "vi":
                put(target, new String[]{
                        "lyrics.background.override", "Nền của bài hát này",
                        "lyrics.lrclib_search.title", "Tìm lời bài hát LRCLIB",
                        "lyrics.lrclib_search.desc", "Tìm theo tên bài hát hoặc nghệ sĩ",
                        "lyrics.lrclib_search.title_hint", "Tiêu đề",
                        "lyrics.lrclib_search.artist_hint", "Nghệ sĩ",
                        "lyrics.lrclib_search.field_title", "Tiêu đề",
                        "lyrics.lrclib_search.field_artist", "Nghệ sĩ",
                        "lyrics.lrclib_search.button", "Tìm trong LRCLIB",
                        "lyrics.lrclib_search.ready", "Tìm theo tên bài hát hoặc nghệ sĩ",
                        "lyrics.lrclib_search.empty_title", "Nhập từ khóa tìm kiếm.",
                        "lyrics.lrclib_search.loading", "Đang tìm…",
                        "lyrics.lrclib_search.no_results", "Không tìm thấy kết quả.",
                        "lyrics.lrclib_search.result_count_format", "%d kết quả",
                        "lyrics.lrclib_search.selecting", "Đang tải lời bài hát LRCLIB đã chọn...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "Không thể tìm lời bài hát: %s"
                });
                break;
            case "id":
                put(target, new String[]{
                        "lyrics.background.override", "Latar untuk Lagu Ini",
                        "lyrics.lrclib_search.title", "Cari Lirik LRCLIB",
                        "lyrics.lrclib_search.desc", "Cari berdasarkan judul atau artis",
                        "lyrics.lrclib_search.title_hint", "Judul",
                        "lyrics.lrclib_search.artist_hint", "Artis",
                        "lyrics.lrclib_search.field_title", "Judul",
                        "lyrics.lrclib_search.field_artist", "Artis",
                        "lyrics.lrclib_search.button", "Cari di LRCLIB",
                        "lyrics.lrclib_search.ready", "Cari berdasarkan judul atau artis",
                        "lyrics.lrclib_search.empty_title", "Masukkan kata kunci pencarian.",
                        "lyrics.lrclib_search.loading", "Mencari…",
                        "lyrics.lrclib_search.no_results", "Tidak ada hasil.",
                        "lyrics.lrclib_search.result_count_format", "%d hasil",
                        "lyrics.lrclib_search.selecting", "Memuat lirik LRCLIB yang dipilih...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "Gagal mencari lirik: %s"
                });
                break;
            case "ms":
                put(target, new String[]{
                        "lyrics.background.override", "Latar untuk Lagu Ini",
                        "lyrics.lrclib_search.title", "Cari Lirik LRCLIB",
                        "lyrics.lrclib_search.desc", "Cari mengikut tajuk atau artis",
                        "lyrics.lrclib_search.title_hint", "Tajuk",
                        "lyrics.lrclib_search.artist_hint", "Artis",
                        "lyrics.lrclib_search.field_title", "Tajuk",
                        "lyrics.lrclib_search.field_artist", "Artis",
                        "lyrics.lrclib_search.button", "Cari di LRCLIB",
                        "lyrics.lrclib_search.ready", "Cari mengikut tajuk atau artis",
                        "lyrics.lrclib_search.empty_title", "Masukkan kata carian.",
                        "lyrics.lrclib_search.loading", "Mencari…",
                        "lyrics.lrclib_search.no_results", "Tiada hasil ditemui.",
                        "lyrics.lrclib_search.result_count_format", "%d hasil",
                        "lyrics.lrclib_search.selecting", "Memuatkan lirik LRCLIB yang dipilih...",
                        "lyrics.lrclib_search.loaded", "LRCLIB ✓",
                        "lyrics.lrclib_search.error_format", "Gagal mencari lirik: %s"
                });
                break;
            case "tr":
                put(target, new String[]{
                        "lyrics.background.override", "Bu Parçanın Arka Planı"
                });
                break;
            case "cs":
                put(target, new String[]{
                        "lyrics.background.override", "Pozadí pro tuto skladbu"
                });
                break;
            default:
                throw new IllegalArgumentException("Unsupported lyrics tools language: " + language);
        }
        if (isLrclibFallbackLanguage(language)) {
            target.put("lyrics.lrclib_search.instrumental", target.get("repo.instrumental"));
            target.put("lyrics.lrclib_search.synced", target.get("lyrics_provider.synced"));
            target.put("lyrics.lrclib_search.plain", target.get("lyrics_provider.plain"));
            target.put("repo.detail.manual_lrclib", target.get("lyrics.lrclib_search.loaded"));
        }
    }

    private static boolean isLrclibFallbackLanguage(String language) {
        switch (language) {
            case "hi": case "ar": case "fa": case "ru": case "sv": case "bn":
            case "it": case "th": case "vi": case "id": case "ms":
                return true;
            default:
                return false;
        }
    }

    private static void put(Map<String, String> target, String[] values) {
        if (values.length % 2 != 0) {
            throw new IllegalStateException("Lyrics tools translation pairs are incomplete");
        }
        for (int index = 0; index < values.length; index += 2) {
            target.put(values[index], values[index + 1]);
        }
    }
}
