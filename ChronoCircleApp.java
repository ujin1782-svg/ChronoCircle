import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.regex.*;
import java.util.stream.Collectors;

/** 24시간 원형 대시보드 기반 개인 일정 관리 프로그램 ChronoCircle. */
public class ChronoCircleApp {

    public static final Color BG_MAIN = new Color(0xF8, 0xFA, 0xFC);
    public static final Color BG_SURFACE = Color.WHITE;
    public static final Color BG_SUBTLE = new Color(0xF1, 0xF5, 0xF9);
    public static final Color PRIMARY_BLUE = new Color(0x43, 0x61, 0xEE);
    public static final Color PRIMARY_BLUE_HOVER = new Color(0x3A, 0x53, 0xD0);
    public static final Color PRIMARY_LIGHT_BG = new Color(0xEE, 0xF2, 0xFF);
    public static final Color PRIMARY_BORDER = new Color(0xC7, 0xD2, 0xFE);
    public static final Color INDIGO_PURPLE = new Color(0x5B, 0x4B, 0xC4);
    public static final Color TEXT_PRIMARY = new Color(0x1E, 0x29, 0x3B);
    public static final Color TEXT_SECONDARY = new Color(0x64, 0x74, 0x8B);
    public static final Color TEXT_MUTED = new Color(0x94, 0xA3, 0xB8);
    public static final Color BORDER_COLOR = new Color(0xE2, 0xE8, 0xF0);
    public static final Color DANGER_RED = new Color(0xEF, 0x44, 0x44);
    public static final Color DANGER_LIGHT = new Color(0xFE, 0xE2, 0xE2);
    public static final Color SUCCESS_GREEN = new Color(0x10, 0xB9, 0x81);
    public static final Color SUCCESS_LIGHT = new Color(0xD1, 0xFA, 0xE5);
    public static final Color WARNING_AMBER = new Color(0xF5, 0x9E, 0x0B);
    public static final Color WARNING_LIGHT = new Color(0xFE, 0xF3, 0xC7);
    public static final Color DARK_NAVY_BTN = new Color(0x2B, 0x30, 0x3A);
    public static final Color SUNDAY_RED = new Color(0xB9, 0x38, 0x29);
    public static final Color SATURDAY_BLUE = new Color(0x1D, 0x5B, 0x9B);

    public static final Color[] SCHEDULE_PALETTE = {
        new Color(0x43, 0x61, 0xEE),
        new Color(0x7C, 0x3A, 0xED),
        new Color(0x0D, 0x94, 0x88),
        new Color(0xEA, 0x58, 0x0C),
        new Color(0xDB, 0x27, 0x77),
        new Color(0x25, 0x63, 0xEB)
    };

    private static String fontFamily = "Dialog";

    /** Look and Feel을 설정하고, 시스템에 설치된 한글 글꼴을 찾아 기본 UI 글꼴로 지정한다. */
    public static void initFontAndLook() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {}

        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        String[] available = ge.getAvailableFontFamilyNames();
        String[] preferred = {
            "Malgun Gothic", "맑은 고딕", "Apple SD Gothic Neo",
            "Noto Sans CJK KR", "Noto Sans KR", "NanumGothic", "나눔고딕", "SansSerif"
        };
        Set<String> set = new HashSet<>(Arrays.asList(available));
        for (String p : preferred) {
            if (set.contains(p)) {
                fontFamily = p;
                break;
            }
        }
        Font base = uiFont(Font.PLAIN, 13);
        Enumeration<Object> keys = UIManager.getDefaults().keys();
        while (keys.hasMoreElements()) {
            Object key = keys.nextElement();
            Object value = UIManager.get(key);
            if (value instanceof javax.swing.plaf.FontUIResource) {
                UIManager.put(key, new javax.swing.plaf.FontUIResource(base));
            }
        }
    }

    public static Font uiFont(int style, int size) {
        return new Font(fontFamily, style, size);
    }

    /** 데이터 객체: 일정 한 건의 정보(제목, 시작/종료 일시, 장소, 설명, 알림 설정)를 담는 객체. */
    public static class ScheduleDTO implements Serializable {
        private static final long serialVersionUID = 1L;
        public String id;
        public String title;
        public LocalDateTime startDateTime;
        public LocalDateTime endDateTime;
        public String location;
        public String description;
        public boolean notificationEnabled;
        public int notificationLeadMinutes; // 0, 5, 10, 15, 30, 60, 1440
        public int repeatIntervalMinutes;   // 0(반복없음), 5, 10, 30, 60, 1440
        public LocalDateTime nextNotificationTime;
        public int colorIndex;

        //기본 생성자
        public ScheduleDTO() {
            this.id = UUID.randomUUID().toString();
            this.title = "";
            this.location = "";
            this.description = "";
            this.notificationEnabled = true;
            this.notificationLeadMinutes = 30;
            this.repeatIntervalMinutes = 0;
            this.colorIndex = 0;
        }
        //매개변수 생성자
        public ScheduleDTO(String id, String title, LocalDateTime start, LocalDateTime end,
                           String location, String description, boolean notiEnabled,
                           int notiLeadMin, int repeatMin, int colorIndex) {
            this.id = (id == null || id.isEmpty()) ? UUID.randomUUID().toString() : id;
            this.title = title != null ? title : "";
            this.startDateTime = start;
            this.endDateTime = end;
            this.location = location != null ? location : "";
            this.description = description != null ? description : "";
            this.notificationEnabled = notiEnabled;
            this.notificationLeadMinutes = notiLeadMin;
            this.repeatIntervalMinutes = repeatMin;
            this.colorIndex = colorIndex;
            recalculateNextNotificationTime();
        }
        //임시 복사본 생성
        public ScheduleDTO copy() {
            ScheduleDTO c = new ScheduleDTO(id, title, startDateTime, endDateTime,
                    location, description, notificationEnabled,
                    notificationLeadMinutes, repeatIntervalMinutes, colorIndex);
            c.nextNotificationTime = this.nextNotificationTime;
            return c;
        }

        /** 시작 시각과 사전 알림 시간으로 다음 알림 시각을 다시 계산한다. */
        public void recalculateNextNotificationTime() {
            if (notificationEnabled && startDateTime != null) {
                this.nextNotificationTime = startDateTime.minusMinutes(notificationLeadMinutes); //ex - 14:30 - 30분
            } else {
                this.nextNotificationTime = null;
            }
        }

        /**
         * @param date 확인할 날짜
         * @return 일정 기간이 해당 날짜를 포함하면 true
         */
        public boolean occursOn(LocalDate date) { //LocalDate -> java제공 클래스 년월일을 담음
            if (startDateTime == null || endDateTime == null) return false;
            LocalDate s = startDateTime.toLocalDate();
            LocalDate e = endDateTime.toLocalDate();
            return !date.isBefore(s) && !date.isAfter(e);
        }

        /**
         * @param dt 기준 일시
         * @return 시작 &lt;= dt &lt; 종료이면 true
         */
        public boolean isOngoingAt(LocalDateTime dt) { // 실행 중인 일정인가
            if (startDateTime == null || endDateTime == null) return false;
            return !dt.isBefore(startDateTime) && dt.isBefore(endDateTime);
        }

        public String getTimeRangeText() {
            DateTimeFormatter tf = DateTimeFormatter.ofPattern("HH:mm"); // 시간:분 형태로 지정
            return startDateTime.format(tf) + " ~ " + endDateTime.format(tf);
        }

        public String getShortTimeRangeText() {
            DateTimeFormatter tf = DateTimeFormatter.ofPattern("HH:mm"); 
            return startDateTime.format(tf) + "~" + endDateTime.format(tf);
        }

        public String getNotificationSummary() { // 남은 시간 알림 문구
            if (!notificationEnabled) return "알림 사용 안 함";
            String lead = formatMinutes(notificationLeadMinutes) + (notificationLeadMinutes == 0 ? " (정각)" : " 전");
            String rep = repeatIntervalMinutes > 0 ? " / " + formatMinutes(repeatIntervalMinutes) + "마다 반복" : " / 반복 없음";
            return lead + rep;
        }

        public static String formatMinutes(int min) {
            if (min == 0) return "시작 시점";
            if (min < 60) return min + "분";
            if (min < 1440) return (min / 60) + "시간";
            return (min / 1440) + "일";
        }
    }

    /** 등록 폼을 채우는 데 쓰는 자연어 문장 분석 결과. */
    public static class ParsedScheduleDTO { // parser가 자연어 분석 후 데이터 저장
        public String title;
        public LocalDateTime startDateTime;
        public LocalDateTime endDateTime;
        public String location;
        public String description;
        public String rawPrompt;
        public String parseConfidenceNote;

        public ParsedScheduleDTO(String title, LocalDateTime startDateTime, LocalDateTime endDateTime,
                                 String location, String description, String rawPrompt, String note) {
            this.title = title;
            this.startDateTime = startDateTime;
            this.endDateTime = endDateTime;
            this.location = location;
            this.description = description;
            this.rawPrompt = rawPrompt;
            this.parseConfidenceNote = note;
        }
    }

    /** 원형 대시보드에 그릴 일정 호(Arc) 하나의 각도와 표시 상태. */
    public static class CircularScheduleSegment { // 원형 대시보드에 표시할 데이터 저장
        public final ScheduleDTO schedule;
        public final double rawStartAngleDeg;
        public final double sweepAngleDeg;
        public final double rotationOffsetDeg;
        public final boolean isOngoing;
        public final boolean isPreviewTarget;
        public final Color segmentColor;
        public Shape renderedArcShape; // 화면에 그려질 호의 모양
        public Rectangle2D calloutCardBounds; // 호 옆에 뜨는 설명 카드의 사각형 영역

        public CircularScheduleSegment(ScheduleDTO schedule, double rawStartAngleDeg, double sweepAngleDeg,
                                       double rotationOffsetDeg, boolean isOngoing, boolean isPreviewTarget, Color color) {
            this.schedule = schedule;
            this.rawStartAngleDeg = rawStartAngleDeg;
            this.sweepAngleDeg = sweepAngleDeg;
            this.rotationOffsetDeg = rotationOffsetDeg;
            this.isOngoing = isOngoing;
            this.isPreviewTarget = isPreviewTarget;
            this.segmentColor = color;
        }
    }

    /** 키워드 검색 결과 목록에 표시할 일정 요약. */
    public static class ScheduleSummary { 
        public final String scheduleId;
        public final String title;
        public final LocalDateTime startDateTime;
        public final LocalDateTime endDateTime;
        public final String location;
        public final String matchedSnippet; // 제목아래 보조설명
        public final Color badgeColor;

        public ScheduleSummary(ScheduleDTO dto, String keyword) { // ScheduleDTO 객체를 받아 데이터를 저장
            this.scheduleId = dto.id;
            this.title = dto.title;
            this.startDateTime = dto.startDateTime;
            this.endDateTime = dto.endDateTime;
            this.location = dto.location;
            this.badgeColor = SCHEDULE_PALETTE[Math.abs(dto.colorIndex) % SCHEDULE_PALETTE.length];
            if (dto.description != null && !dto.description.isEmpty()) {
                this.matchedSnippet = dto.description;
            } else if (dto.location != null && !dto.location.isEmpty()) {
                this.matchedSnippet = "장소: " + dto.location;
            } else {
                this.matchedSnippet = dto.getTimeRangeText();
            }
        }
    } // ScheduleDTO, ParsedScheduleDTO, CircularScheduleSegment, ScheduleSummary --> 값이 섞이지 않게 함, 설계 세분화

    /** 저장소: 작성 중인 일정 폼 내용을 메모리에 임시 보관한다(프로그램이 종료되면 사라짐). */
    public static class DraftSessionManager { // 임시 보관 상자를 만든다.
        private final Map<String, ScheduleDTO> sessionCache = new HashMap<>(); // Map 자료구조로 메모리에만 ScheduleDTO을 임시저장하는 공간 만듦
        private static final String ACTIVE_DRAFT_KEY = "CURRENT_FORM_DRAFT";
        private LocalDateTime lastSavedAt;

        /**
         * 제목, 장소, 설명 중 하나라도 입력돼 있으면 사본을 보관하고, 모두 비어 있으면 보관본을 지운다.
         *
         * @param draft 현재 폼 내용
         */
        public void saveDraft(ScheduleDTO draft) { // 작성된 폼이 하나라도 있는지 확인한다.
            if (draft == null) return;
            boolean hasContent = (draft.title != null && !draft.title.trim().isEmpty())
                    || (draft.location != null && !draft.location.trim().isEmpty())
                    || (draft.description != null && !draft.description.trim().isEmpty());
            if (hasContent) {
                sessionCache.put(ACTIVE_DRAFT_KEY, draft.copy());
                lastSavedAt = LocalDateTime.now();
            } else { //폼 입력 데이터가 없으면 키 삭제
                sessionCache.remove(ACTIVE_DRAFT_KEY);
                lastSavedAt = null;
            }
        }

        public ScheduleDTO getDraft() {
            ScheduleDTO d = sessionCache.get(ACTIVE_DRAFT_KEY);
            return d != null ? d.copy() : null;
        }

        public boolean hasDraft() {
            return sessionCache.containsKey(ACTIVE_DRAFT_KEY);
        }

        public void clearDraft() {
            sessionCache.remove(ACTIVE_DRAFT_KEY);
            lastSavedAt = null;
        }

        public LocalDateTime getLastSavedAt() {
            return lastSavedAt;
        }
    }

    /** 사용자 홈 폴더의 <code>.chronocircle_config.properties</code>에 앱 설정(Gemini 키, 시작 옵션)을 저장한다. */
    public static class AppSettings {
        /** 시작할 때 오늘 샘플 일정을 현재 시각 기준으로 다시 배치할지 (기본값: 켬) */
        public static final String ALIGN_SAMPLES_ON_STARTUP = "startup.alignSamplesToNow";

        private AppSettings() {}

        /** 시스템 속성 chronocircle.config가 있으면 그 경로를, 없으면 사용자 홈 폴더의 기본 설정 파일을 쓴다. */
        public static Path configPath() {
            String custom = System.getProperty("chronocircle.config");
            if (custom != null && !custom.trim().isEmpty()) return Paths.get(custom.trim());
            return Paths.get(System.getProperty("user.home"), ".chronocircle_config.properties");
        }

        public static synchronized Properties load() {
            Properties p = new Properties();
            Path path = configPath();
            if (Files.exists(path)) {
                try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    p.load(r);
                } catch (IOException ignored) {}
            }
            return p;
        }

        public static synchronized void store(Properties p) throws IOException {
            Path path = configPath();
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                p.store(w, "ChronoCircle settings");
            }
            try {
                Files.setPosixFilePermissions(path, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException | IOException ignored) {
                // Windows는 POSIX 권한을 지원하지 않는다. 홈 폴더 자체가 사용자 전용이다.
            }
        }

        public static boolean getBoolean(String key, boolean defaultValue) {
            String v = load().getProperty(key);
            return v == null ? defaultValue : Boolean.parseBoolean(v.trim());
        }

        public static synchronized void setBoolean(String key, boolean value) throws IOException {
            Properties p = load();
            p.setProperty(key, Boolean.toString(value));
            store(p);
        }

        public static boolean isAlignSamplesOnStartup() {
            return getBoolean(ALIGN_SAMPLES_ON_STARTUP, true);
        }
    }

    /** 일정 목록을 관리하고 사용자 홈 폴더의 <code>.chronocircle_schedules_v2.ser</code> 파일에 직렬화해 저장한다. */
    public static class ScheduleRepository {
        private final List<ScheduleDTO> schedules = new ArrayList<>();
        private final Path storagePath;

        /** 데모 시각 메뉴가 쓰는 와이어프레임 기준일. 이 날짜에는 항상 샘플 일과가 들어간다. */
        public static final LocalDate WIREFRAME_DATE = LocalDate.of(2026, 10, 15);

        public ScheduleRepository() {
            this(defaultStoragePath());
        }

        /** @param storagePath 일정을 저장할 직렬화 파일 경로 (테스트용으로 다른 파일을 지정할 수 있다) */
        public ScheduleRepository(Path storagePath) {
            this.storagePath = storagePath; // 직렬화 파일(.ser) 경로
            if (!loadFromDisk()) {
                seedInitialData();
                saveToDisk();
            }
        }

        /** 시스템 속성 chronocircle.data가 있으면 그 경로를, 없으면 사용자 홈 폴더의 기본 파일을 쓴다. */
        public static Path defaultStoragePath() {
            String custom = System.getProperty("chronocircle.data");
            if (custom != null && !custom.trim().isEmpty()) return Paths.get(custom.trim());
            return Paths.get(System.getProperty("user.home"), ".chronocircle_schedules_v2.ser");
        }

        public Path getStoragePath() {
            return storagePath;
        }

        /**
         * 저장된 일정을 모두 지우고 샘플 데이터로 다시 채운다. 기존 파일은 같은 폴더에 .bak으로 백업한다.
         *
         * @return 백업 파일 경로 (기존 파일이 없었으면 null)
         */
        public synchronized Path resetToSampleData() {
            Path backup = null;
            try {
                if (Files.exists(storagePath)) {
                    String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
                    backup = storagePath.resolveSibling(storagePath.getFileName() + "." + stamp + ".bak");
                    Files.copy(storagePath, backup, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                backup = null;
            }
            seedInitialData();
            saveToDisk();
            return backup;
        }

        /** 와이어프레임 기준일, 오늘, 내일의 하루 일과와 이번 달 주요 일정을 샘플로 넣는다. */
        private void seedInitialData() {
            schedules.clear();
            LocalDate today = LocalDate.now();

            seedDaySchedules(WIREFRAME_DATE);
            seedDaySchedules(today);
            seedDaySchedules(today.plusDays(1));

            LocalDate baseMonth = today.withDayOfMonth(1);
            addSample(baseMonth.withDayOfMonth(5), 10, 0, 11, 30,
                    "소프트웨어설계 중간 점검", "공대 7호관 402호",
                    "Usecase Diagram 및 Sequence Diagram 발표 자료 최종 검토", true, 30, 0, 1);
            addSample(baseMonth.withDayOfMonth(8), 14, 0, 16, 0,
                    "UI/UX 프로토타입 피드백 미팅", "창업보육센터 세미나실",
                    "원형 대시보드 회전 인터랙션 및 탭 전환 애니메이션 사용성 평가", true, 15, 0, 2);
            addSample(baseMonth.withDayOfMonth(10), 15, 0, 16, 0,
                    "캡스톤 프로젝트 최종 회의", "소프트웨어공학 연구실",
                    "AI 자연어 파싱 모듈 및 임시 저장 매커니즘 통합 테스트", true, 30, 0, 0);
            addSample(baseMonth.withDayOfMonth(20), 13, 30, 15, 30,
                    "데이터베이스 인덱스 튜닝 실습", "전산실습실 301호",
                    "키워드 기반 고속 일정 검색 쿼리 최적화 실습", true, 30, 0, 3);
            addSample(baseMonth.withDayOfMonth(24), 18, 0, 20, 0,
                    "전남대 SW 해커톤 팀 빌딩", "정보마루 컨퍼런스홀",
                    "ChronoCircle 데스크톱 앱 데모 시연 및 팀원 네트워킹", true, 60, 0, 4);
            addSample(baseMonth.withDayOfMonth(28), 11, 0, 12, 30,
                    "지도교수님 정기 면담", "공대 7호관 교수연구실",
                    "진도 보고서 제출 및 향후 개발 일정 논의", true, 30, 0, 5);
        }

        /**
         * 하루 샘플 일과 한 건의 틀. 고정 시각(기본 배치)과 현재 시각 기준 상대 위치(재배치용)를 함께 가진다.
         * 재배치하면 특강은 진행 중, 실습은 약 2분 뒤 알림, 나머지는 이전/이후 일정이 된다.
         */
        private static final class DaySample {
            final String title, location, description;
            final boolean notify;
            final int leadMin, colorIdx;
            final int sh, sm, eh, em;
            final int offsetMin, durationMin;

            DaySample(String title, String location, String description, boolean notify, int leadMin, int colorIdx,
                      int sh, int sm, int eh, int em, int offsetMin, int durationMin) {
                this.title = title; this.location = location; this.description = description;
                this.notify = notify; this.leadMin = leadMin; this.colorIdx = colorIdx;
                this.sh = sh; this.sm = sm; this.eh = eh; this.em = em;
                this.offsetMin = offsetMin; this.durationMin = durationMin;
            }
        }

        private static final List<DaySample> DAY_SAMPLES = List.of(
                new DaySample("모닝 러닝 & 스트레칭", "대운동장 트랙",
                        "상쾌한 하루 시작을 위한 5km 조깅 및 코어 스트레칭", false, 10, 3,
                        8, 30, 9, 30, -180, 60),
                new DaySample("소프트웨어공학 특강", "공대 7호관",
                        "객체지향 설계 원칙(SOLID) 및 UML 다이어그램 실무 적용 특강", true, 30, 0,
                        11, 0, 13, 0, -40, 60),
                new DaySample("데이터베이스 시스템 실습", "전산실습실 301호",
                        "트랜잭션 격리 수준 실험 및 실행 계획(Execution Plan) 분석 실습", true, 15, 2,
                        13, 30, 15, 0, 17, 75),
                new DaySample("캡스톤 프로젝트 중간 회의", "소프트웨어공학 연구실",
                        "Java Swing 원형 타임라인 렌더링 및 자연어 프롬프트 파서 코드 리뷰", true, 15, 1,
                        15, 30, 17, 0, 120, 90),
                new DaySample("알고리즘 스터디", "중앙도서관 그룹스터디룸 B",
                        "그래프 탐색(BFS/DFS) 및 다이나믹 프로그래밍 실전 문제 풀이", true, 30, 4,
                        19, 0, 21, 0, 240, 120));

        private void seedDaySchedules(LocalDate date) {
            for (DaySample t : DAY_SAMPLES) {
                addSample(date, t.sh, t.sm, t.eh, t.em, t.title, t.location, t.description, t.notify, t.leadMin, 0, t.colorIdx);
            }
        }

        private static boolean isDaySample(ScheduleDTO s) {
            for (DaySample t : DAY_SAMPLES) {
                if (t.title.equals(s.title) && t.location.equals(s.location)) return true;
            }
            return false;
        }

        /**
         * 오늘 날짜의 하루 샘플 일과를 현재 시각 기준으로 다시 배치한다. 직접 만든 일정과 다른 날짜는 건드리지 않는다.
         * 하루를 벗어나는 일정은 오늘 안으로 잘라 내거나 넣지 않는다.
         *
         * @param now 기준 일시
         * @return 새로 배치한 샘플 일정 수
         */
        public synchronized int alignTodaySamplesToNow(LocalDateTime now) {
            LocalDate today = now.toLocalDate();
            LocalDateTime base = now.truncatedTo(ChronoUnit.MINUTES);
            LocalDateTime dayStart = today.atStartOfDay();
            LocalDateTime dayEnd = today.atTime(23, 59);

            schedules.removeIf(s -> isDaySample(s) && s.startDateTime.toLocalDate().equals(today));

            int added = 0;
            for (DaySample t : DAY_SAMPLES) {
                LocalDateTime s = base.plusMinutes(t.offsetMin);
                LocalDateTime e = s.plusMinutes(t.durationMin);
                if (s.isBefore(dayStart)) s = dayStart;
                if (e.isAfter(dayEnd)) e = dayEnd;
                if (ChronoUnit.MINUTES.between(s, e) < 15) continue;
                schedules.add(new ScheduleDTO(UUID.randomUUID().toString(), t.title, s, e,
                        t.location, t.description, t.notify, t.leadMin, 0, t.colorIdx));
                added++;
            }
            saveToDisk();
            return added;
        }

        private void addSample(LocalDate date, int sh, int sm, int eh, int em,
                               String title, String loc, String desc,
                               boolean noti, int leadMin, int repMin, int colorIdx) {
            LocalDateTime s = LocalDateTime.of(date, LocalTime.of(sh, sm));
            LocalDateTime e = LocalDateTime.of(date, LocalTime.of(eh, em));
            for (ScheduleDTO existing : schedules) {
                if (existing.title.equals(title) && existing.startDateTime.equals(s)) {
                    return;
                }
            }
            schedules.add(new ScheduleDTO(UUID.randomUUID().toString(), title, s, e, loc, desc, noti, leadMin, repMin, colorIdx));
        }

        public synchronized List<ScheduleDTO> findAll() {
            return schedules.stream()
                    .map(ScheduleDTO::copy)
                    .sorted(Comparator.comparing(a -> a.startDateTime))
                    .collect(Collectors.toList());
        }

        /**
         * @param date 조회할 날짜
         * @return 해당 날짜에 걸친 일정 목록 (시작 시각 순)
         */
        public synchronized List<ScheduleDTO> findByDate(LocalDate date) {
            return schedules.stream()
                    .filter(s -> s.occursOn(date))
                    .map(ScheduleDTO::copy)
                    .sorted(Comparator.comparing(a -> a.startDateTime))
                    .collect(Collectors.toList());
        }

        public synchronized Optional<ScheduleDTO> findById(String id) {
            return schedules.stream()
                    .filter(s -> Objects.equals(s.id, id))
                    .findFirst()
                    .map(ScheduleDTO::copy);
        }

        /**
         * 같은 ID의 일정이 있으면 교체하고, 없으면 추가한 뒤 파일에 저장한다.
         *
         * @param dto 저장할 일정
         */
        public synchronized void upsert(ScheduleDTO dto) {
            ScheduleDTO copy = dto.copy();
            copy.recalculateNextNotificationTime();
            for (int i = 0; i < schedules.size(); i++) {
                if (Objects.equals(schedules.get(i).id, copy.id)) {
                    schedules.set(i, copy);
                    saveToDisk();
                    return;
                }
            }
            if (copy.id == null || copy.id.isEmpty()) {
                copy.id = UUID.randomUUID().toString();
            }
            schedules.add(copy);
            saveToDisk();
        }

        /**
         * 반복 알림의 다음 알림 시각만 바꿔 저장한다. upsert는 알림 시각을 처음 값으로 다시 계산하므로 여기서는 쓰지 않는다.
         *
         * @param id 일정 ID
         * @param next 다음 알림 시각
         */
        public synchronized void updateNextNotificationTime(String id, LocalDateTime next) {
            for (ScheduleDTO s : schedules) {
                if (Objects.equals(s.id, id)) {
                    s.nextNotificationTime = next;
                    saveToDisk();
                    return;
                }
            }
        }

        public synchronized boolean deleteById(String id) {
            boolean removed = schedules.removeIf(s -> Objects.equals(s.id, id));
            if (removed) saveToDisk();
            return removed;
        }

        /**
         * 주어진 시간대와 겹치는 일정을 찾는다.
         *
         * @param start 시작 일시
         * @param end 종료 일시
         * @param excludeId 검사에서 제외할 일정 ID (수정 중인 자기 자신)
         * @return 시간이 겹치는 일정 목록
         */
        public synchronized List<ScheduleDTO> findOverlapping(LocalDateTime start, LocalDateTime end, String excludeId) {
            return schedules.stream()
                    .filter(s -> !Objects.equals(s.id, excludeId))
                    .filter(s -> s.startDateTime.isBefore(end) && start.isBefore(s.endDateTime))
                    .map(ScheduleDTO::copy)
                    .collect(Collectors.toList());
        }

        @SuppressWarnings("unchecked")
        private boolean loadFromDisk() {
            if (!Files.exists(storagePath)) return false;
            try (ObjectInputStream ois = new ObjectInputStream(Files.newInputStream(storagePath))) {
                Object obj = ois.readObject();
                if (obj instanceof List) {
                    schedules.clear();
                    schedules.addAll((List<ScheduleDTO>) obj);
                    return !schedules.isEmpty();
                }
            } catch (Exception ignored) {}
            return false;
        }

        public synchronized void saveToDisk() {
            try (ObjectOutputStream oos = new ObjectOutputStream(Files.newOutputStream(storagePath))) {
                oos.writeObject(new ArrayList<>(schedules));
            } catch (Exception ignored) {}
        }
    }

    /**
     * 한국어 자연어 문장에서 날짜, 시간, 장소, 제목을 추출하는 파서.
     *
     * <p>Gemini API 키가 있으면 Gemini(LLM)에 JSON 형식 추출을 요청해 그 결과를 쓴다.
     * 키가 없거나, 호출이 실패하거나, 응답이 형식에 맞지 않으면 내장 정규식 규칙으로 분석한다.</p>
     *
     * <p>키는 앱의 [AI 키] 설정 창에서 등록하거나(사용자 홈 폴더의 <code>.chronocircle_config.properties</code>에 저장),
     * 환경 변수 <code>GEMINI_API_KEY</code> 또는 시스템 속성 <code>gemini.api.key</code>로 지정한다.
     * 우선순위는 시스템 속성 &gt; 앱 설정 &gt; 환경 변수이다.
     * 모델은 설정 창이나 <code>GEMINI_MODEL</code>(기본값 {@value #DEFAULT_MODEL})로 바꿀 수 있다.</p>
     */
    public static class AIPromptParser {
        public static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
        /** 서버 연결 제한 시간(ms). 정상 연결은 1초 이내다. */
        static final int CONNECT_TIMEOUT_MS = 3000;
        /**
         * 응답 대기 제한 시간(ms). gemini-3.5-flash-lite 실측 응답은 1.1~1.8초(중앙값 약 1.4초)였으므로
         * 약 3배 여유를 둔다. 넘기면 내장 파서로 즉시 대신 분석한다.
         */
        static final int READ_TIMEOUT_MS = 5000;
        private static final String API_BASE = "https://generativelanguage.googleapis.com/v1beta/models/";

        /**
         * @param promptText 사용자가 입력한 문장
         * @param referenceDate "내일", "다음 주" 같은 상대 날짜의 기준일
         * @return 분석 결과. {@link ParsedScheduleDTO#parseConfidenceNote}에 어떤 방식으로 분석했는지 적힌다
         */
        public ParsedScheduleDTO extractScheduleData(String promptText, LocalDate referenceDate) {
            return extractScheduleData(promptText, referenceDate, LocalDateTime.now());
        }

        /**
         * @param promptText 사용자가 입력한 문장
         * @param referenceDate "내일", "다음 주" 같은 상대 날짜의 기준일 (달력에서 선택한 날짜)
         * @param now "10분 뒤", "지금" 같은 표현의 기준이 되는 현재 시각
         * @return 분석 결과
         */
        public ParsedScheduleDTO extractScheduleData(String promptText, LocalDate referenceDate, LocalDateTime now) {
            if (promptText == null || promptText.trim().isEmpty()) {
                return new ParsedScheduleDTO("", LocalDateTime.of(referenceDate, LocalTime.of(15, 0)),
                        LocalDateTime.of(referenceDate, LocalTime.of(16, 0)), "", "", "", "입력된 문장이 없습니다.");
            }

            String text = promptText.trim();
            String apiKey = resolveApiKey();
            // "N분 뒤"처럼 현재 시각 기준 표현은 내장 파서가 정확하게 즉시 계산하므로 Gemini를 부르지 않는다.
            if (apiKey == null || findRelativeTime(text) != null) {
                return parseKoreanNaturalLanguage(text, referenceDate, now);
            }
            try {
                return callGeminiApi(text, referenceDate, now, apiKey);
            } catch (Exception e) {
                ParsedScheduleDTO fallback = parseKoreanNaturalLanguage(text, referenceDate, now);
                fallback.parseConfidenceNote = "Gemini 분석 실패(" + e.getMessage() + "), 내장 파서 사용 — " + fallback.parseConfidenceNote;
                return fallback;
            }
        }

        /** "지금부터 1시간 반 뒤", "30분 후에", "지금 시간으로 부터 1분 뒤에" 같은 현재 시각 기준 표현 */
        static final Pattern RELATIVE_TIME = Pattern.compile(
                "(?:(?:지금|현재)(?:\\s*(?:시간|시각))?\\s*(?:으로|에서)?\\s*부터\\s*)?"
                + "(?:(\\d{1,3})\\s*시간\\s*(반)?\\s*)?(?:(\\d{1,4})\\s*분\\s*)?"
                + "(?:뒤|후|있다가|이따가|지나서)(?:에)?");

        /** @return 숫자가 들어 있는 상대 시간 표현의 Matcher (없으면 null). "회의 후"처럼 숫자 없는 '후'는 무시한다. */
        static Matcher findRelativeTime(String text) {
            Matcher m = RELATIVE_TIME.matcher(text);
            while (m.find()) {
                if (m.group(1) != null || m.group(3) != null) return m;
            }
            return null;
        }

        /**
         * 구어체 어미를 일정 제목에 어울리는 명사형으로 바꾼다. 예: "아침밥 먹을거야" → "아침밥 먹기", "공부할 예정" → "공부하기".
         */
        static String tidyTitle(String title) {
            String t = title.replaceAll("[.!?~]+$", "").trim();
            t = t.replaceAll("^(지금|이제|곧)\\s+", "").trim();
            Matcher m = Pattern.compile("^(.*\\S)\\s*(?:거야|거예요|거에요|거임|거|게요|게|래요|래|예정이야|예정이에요|예정입니다|예정)$").matcher(t);
            if (m.find()) {
                String head = m.group(1).trim();
                char last = head.charAt(head.length() - 1);
                if (last == '을') {
                    head = head.substring(0, head.length() - 1).trim() + "기";
                } else if (last >= 0xAC00 && last <= 0xD7A3 && (last - 0xAC00) % 28 == 8) {
                    // 받침 ㄹ (예: 할 → 하기, 갈 → 가기)
                    head = head.substring(0, head.length() - 1) + (char) (last - 8) + "기";
                }
                if (!head.isEmpty()) t = head;
            }
            return t;
        }

        private static final String CONFIG_KEY = "gemini.api.key";
        private static final String CONFIG_MODEL = "gemini.model";

        /** Gemini API 키를 발급받는 Google AI Studio 페이지 */
        public static final String API_KEY_PAGE = "https://aistudio.google.com/apikey";

        public static Path configPath() {
            return AppSettings.configPath();
        }

        private static Properties loadConfig() {
            return AppSettings.load();
        }

        private static void storeConfig(Properties p) throws IOException {
            AppSettings.store(p);
        }

        private static String blankToNull(String s) {
            return (s == null || s.trim().isEmpty()) ? null : s.trim();
        }

        /** @return 앱 설정 창에서 저장한 키 (없으면 null) */
        public static String getSavedApiKey() {
            return blankToNull(loadConfig().getProperty(CONFIG_KEY));
        }

        /** @return 앱 설정 창에서 저장한 모델 이름 (없으면 null) */
        public static String getSavedModel() {
            return blankToNull(loadConfig().getProperty(CONFIG_MODEL));
        }

        /**
         * 키와 모델을 설정 파일에 저장한다. 값이 비어 있으면 해당 항목을 지운다.
         *
         * @param apiKey Gemini API 키
         * @param model 모델 이름 (비우면 기본 모델)
         */
        public static void saveSettings(String apiKey, String model) throws IOException {
            Properties p = loadConfig();
            if (blankToNull(apiKey) == null) p.remove(CONFIG_KEY); else p.setProperty(CONFIG_KEY, apiKey.trim());
            if (blankToNull(model) == null) p.remove(CONFIG_MODEL); else p.setProperty(CONFIG_MODEL, model.trim());
            storeConfig(p);
        }

        /** 설정 파일에 저장한 키를 지운다 (모델 설정은 남긴다). */
        public static void clearSavedApiKey() throws IOException {
            Properties p = loadConfig();
            p.remove(CONFIG_KEY);
            storeConfig(p);
        }

        /** @return 지금 쓰이는 키의 출처: "시스템 속성", "앱 설정", "환경 변수" 또는 null(키 없음) */
        public static String describeKeySource() {
            if (blankToNull(System.getProperty("gemini.api.key")) != null) return "시스템 속성";
            if (getSavedApiKey() != null) return "앱 설정";
            if (blankToNull(System.getenv("GEMINI_API_KEY")) != null) return "환경 변수";
            return null;
        }

        /** @return 앞 4자리와 뒤 4자리만 보이게 가린 키 */
        public static String maskKey(String key) {
            if (key == null) return "";
            String k = key.trim();
            if (k.length() <= 8) return "****";
            return k.substring(0, 4) + "…" + k.substring(k.length() - 4);
        }

        public static String resolveApiKey() {
            String key = blankToNull(System.getProperty("gemini.api.key"));
            if (key == null) key = getSavedApiKey();
            if (key == null) key = blankToNull(System.getenv("GEMINI_API_KEY"));
            return key;
        }

        public static String resolveModel() {
            String model = getSavedModel();
            if (model == null) model = blankToNull(System.getenv("GEMINI_MODEL"));
            return model == null ? DEFAULT_MODEL : model;
        }

        /**
         * 키로 모델 정보를 조회해 키가 유효한지 확인한다. 일정 분석 요청은 보내지 않는다.
         *
         * @param apiKey 확인할 키
         * @param model 확인할 모델 (비우면 기본 모델)
         * @return 결과 안내 문구
         * @throws IOException 키가 잘못됐거나 네트워크 오류일 때 (메시지에 원인)
         */
        public static String testConnection(String apiKey, String model) throws IOException {
            String m = blankToNull(model) == null ? DEFAULT_MODEL : model.trim();
            HttpURLConnection conn = (HttpURLConnection) new URL(API_BASE + m).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("x-goog-api-key", apiKey.trim());
            int code;
            try {
                code = conn.getResponseCode();
            } catch (IOException e) {
                throw new IOException("네트워크 오류: " + e.getMessage());
            } finally {
                conn.disconnect();
            }
            if (code == 200) return "연결 성공: " + m + " 모델을 사용할 수 있습니다.";
            if (code == 400 || code == 401 || code == 403) throw new IOException("키가 올바르지 않습니다 (HTTP " + code + ")");
            if (code == 404) throw new IOException("이 키로 " + m + " 모델을 쓸 수 없습니다 (HTTP 404)");
            throw new IOException("확인 실패 (HTTP " + code + ")");
        }

        private ParsedScheduleDTO callGeminiApi(String promptText, LocalDate refDate, LocalDateTime now, String apiKey) throws IOException {
            String model = resolveModel();
            String body;
            try {
                body = postGenerateContent(model, apiKey, buildGeminiRequest(promptText, refDate, now, thinkingConfigFor(model)));
            } catch (IOException e) {
                // 모델이 thinking 설정을 지원하지 않으면(HTTP 400) 설정 없이 한 번 더 요청한다.
                if (!"HTTP 400".equals(e.getMessage())) throw e;
                body = postGenerateContent(model, apiKey, buildGeminiRequest(promptText, refDate, now, null));
            }
            ParsedScheduleDTO result = parseGeminiResponse(body, promptText, refDate);
            result.parseConfidenceNote = "Gemini(" + model + ") " + result.parseConfidenceNote;
            return result;
        }

        private static String postGenerateContent(String model, String apiKey, String requestJson) throws IOException {
            HttpURLConnection conn = (HttpURLConnection) new URL(API_BASE + model + ":generateContent").openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("x-goog-api-key", apiKey);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(requestJson.getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            return body;
        }

        /**
         * 응답 지연의 대부분은 모델의 추론(thinking) 단계에서 생기므로 단순 추출 작업에서는 최소로 줄인다.
         * Gemini 2.x는 thinkingBudget, 3 이후는 thinkingLevel을 쓴다.
         *
         * @return generationConfig에 넣을 thinkingConfig JSON (해당 없음이면 null)
         */
        static String thinkingConfigFor(String model) {
            String m = model.toLowerCase(Locale.ROOT);
            if (m.startsWith("gemini-1")) return null;
            if (m.startsWith("gemini-2")) {
                return m.contains("pro") ? "{\"thinkingBudget\":128}" : "{\"thinkingBudget\":0}";
            }
            return m.contains("pro") ? "{\"thinkingLevel\":\"low\"}" : "{\"thinkingLevel\":\"minimal\"}";
        }

        static String buildGeminiRequest(String promptText, LocalDate refDate, LocalDateTime now, String thinkingConfig) {
            String instruction = "한국어 일정 문장에서 일정 정보를 JSON으로 추출한다.\n"
                    + "현재 시각: " + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + " ("
                    + now.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.KOREAN) + ")\n"
                    + "기준일(달력에서 선택한 날짜): " + refDate + " ("
                    + refDate.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.KOREAN) + ")\n"
                    + "규칙:\n"
                    + "- '내일', '다음 주 수요일' 같은 상대 날짜는 기준일로부터 계산한다.\n"
                    + "- '지금', 'N분 뒤', 'N시간 후', '이따가', '곧' 같은 표현은 현재 시각으로부터 계산한다.\n"
                    + "- 문장이 구어체이거나 어순이 엉망이어도 날짜와 시각을 최대한 추론한다.\n"
                    + "- 시각이 명시되지 않으면 문맥으로 추정한다 (아침/아침밥 08:00, 점심 12:00, 저녁/저녁밥 18:00, 밤 21:00). 단서가 전혀 없으면 15:00.\n"
                    + "- '3시'처럼 오전/오후가 없고 1~6시면 오후로 본다.\n"
                    + "- date는 YYYY-MM-DD, startTime과 endTime은 24시간제 HH:mm. 종료 시각이나 소요 시간이 없으면 endTime은 빈 문자열.\n"
                    + "- title은 날짜·시간·장소·요청/어미 표현을 빼고 짧은 명사형으로 쓴다 (예: '아침밥 먹을거야' -> '아침 식사', '회의 잡아줘' -> '회의').\n"
                    + "- 장소가 없으면 location은 빈 문자열.\n"
                    + "문장: " + promptText;
            return "{\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":" + jsonQuote(instruction) + "}]}],"
                    + "\"generationConfig\":{"
                    + "\"temperature\":0,\"maxOutputTokens\":256,"
                    + (thinkingConfig == null ? "" : "\"thinkingConfig\":" + thinkingConfig + ",")
                    + "\"responseMimeType\":\"application/json\","
                    + "\"responseSchema\":{\"type\":\"OBJECT\",\"properties\":{"
                    + "\"title\":{\"type\":\"STRING\"},\"date\":{\"type\":\"STRING\"},"
                    + "\"startTime\":{\"type\":\"STRING\"},\"endTime\":{\"type\":\"STRING\"},"
                    + "\"location\":{\"type\":\"STRING\"}},"
                    + "\"required\":[\"title\",\"date\",\"startTime\",\"endTime\",\"location\"]}}}";
        }

        /**
         * generateContent 응답 본문에서 일정 정보를 꺼낸다.
         *
         * @param body Gemini 응답 JSON
         * @param rawPrompt 사용자가 입력한 원문
         * @param refDate 기준일 (날짜를 못 읽었을 때 사용)
         * @return 분석 결과
         * @throws IOException 응답 구조나 날짜·시간 형식이 맞지 않을 때
         */
        static ParsedScheduleDTO parseGeminiResponse(String body, String rawPrompt, LocalDate refDate) throws IOException {
            Object root = MiniJson.parse(body);
            Object text = MiniJson.path(root, "candidates", 0, "content", "parts", 0, "text");
            if (!(text instanceof String)) {
                throw new IOException("응답에 결과 텍스트가 없음");
            }
            Object data = MiniJson.parse((String) text);
            if (!(data instanceof Map)) {
                throw new IOException("결과가 JSON 객체가 아님");
            }
            Map<?, ?> m = (Map<?, ?>) data;
            String title = tidyTitle(str(m.get("title")));
            String location = str(m.get("location"));
            LocalDate date;
            LocalTime start;
            try {
                date = str(m.get("date")).isEmpty() ? refDate : LocalDate.parse(str(m.get("date")));
                start = LocalTime.parse(str(m.get("startTime")).isEmpty() ? "15:00" : str(m.get("startTime")));
            } catch (Exception e) {
                throw new IOException("날짜/시간 형식 오류");
            }
            LocalDateTime startDT = LocalDateTime.of(date, start);
            LocalDateTime endDT = startDT.plusHours(1);
            if (!str(m.get("endTime")).isEmpty()) {
                try {
                    LocalDateTime e = LocalDateTime.of(date, LocalTime.parse(str(m.get("endTime"))));
                    if (e.isAfter(startDT)) endDT = e;
                } catch (Exception ignored) {}
            }
            if (title.isEmpty()) {
                title = location.isEmpty() ? "새 스마트 일정" : location + " 미팅";
            }
            String note = String.format("분석 완료: %s %s (%s)",
                    date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")),
                    start.format(DateTimeFormatter.ofPattern("HH:mm")),
                    location.isEmpty() ? "장소 미지정" : location);
            return new ParsedScheduleDTO(title, startDT, endDT, location,
                    "자연어 입력 원문: \"" + rawPrompt + "\"", rawPrompt, note);
        }

        private static String str(Object o) {
            return o == null ? "" : o.toString().trim();
        }

        private static String jsonQuote(String s) {
            StringBuilder sb = new StringBuilder("\"");
            for (char c : s.toCharArray()) {
                switch (c) {
                    case '"': sb.append("\\\""); break;
                    case '\\': sb.append("\\\\"); break;
                    case '\n': sb.append("\\n"); break;
                    case '\r': sb.append("\\r"); break;
                    case '\t': sb.append("\\t"); break;
                    default:
                        if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                        else sb.append(c);
                }
            }
            return sb.append('"').toString();
        }

        /**
         * 날짜, 시간 범위, 소요 시간, 장소 순으로 문장에서 떼어 내고, 남은 문자열을 제목으로 쓴다.
         * 시간이 없으면 15시, 소요 시간이 없으면 1시간으로 정한다.
         *
         * @param raw 원문
         * @param baseDate 상대 날짜의 기준일
         * @return 분석 결과
         */
        public ParsedScheduleDTO parseKoreanNaturalLanguage(String raw, LocalDate baseDate) {
            return parseKoreanNaturalLanguage(raw, baseDate, LocalDateTime.now());
        }

        /**
         * @param now "N분 뒤" 같은 현재 시각 기준 표현의 기준 시각
         */
        public ParsedScheduleDTO parseKoreanNaturalLanguage(String raw, LocalDate baseDate, LocalDateTime now) {
            String working = raw.trim();
            LocalDate targetDate = baseDate;

            Matcher mRel = findRelativeTime(working);
            if (mRel != null) {
                long minutes = (mRel.group(1) != null ? Long.parseLong(mRel.group(1)) * 60 : 0)
                        + (mRel.group(2) != null ? 30 : 0)
                        + (mRel.group(3) != null ? Long.parseLong(mRel.group(3)) : 0);
                // 분 단위 일정이므로 가장 가까운 분으로 반올림한다.
                LocalDateTime relStart = now.plusMinutes(minutes).plusSeconds(30).truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
                working = (working.substring(0, mRel.start()) + " " + working.substring(mRel.end()));
                working = working.replaceAll("(지금|현재)(\\s*(시간|시각))?\\s*(으로|에서)?\\s*부터", " ");
                return buildParsed(raw, working, relStart, null, "빠른 분석(현재 시각 기준)");
            }

            Matcher mFullDate = Pattern.compile("(20\\d{2})[년.\\-/\\s]+(\\d{1,2})[월.\\-/\\s]+(\\d{1,2})일?").matcher(working);
            Matcher mMonthDay = Pattern.compile("(\\d{1,2})월\\s*(\\d{1,2})일").matcher(working);

            if (mFullDate.find()) {
                int y = Integer.parseInt(mFullDate.group(1));
                int m = Math.max(1, Math.min(12, Integer.parseInt(mFullDate.group(2))));
                int d = Math.max(1, Math.min(28, Integer.parseInt(mFullDate.group(3))));
                try { targetDate = LocalDate.of(y, m, Integer.parseInt(mFullDate.group(3))); }
                catch (Exception e) { targetDate = LocalDate.of(y, m, d); }
                working = working.replace(mFullDate.group(0), " ");
            } else if (mMonthDay.find()) {
                int m = Math.max(1, Math.min(12, Integer.parseInt(mMonthDay.group(1))));
                int d = Integer.parseInt(mMonthDay.group(2));
                try { targetDate = LocalDate.of(baseDate.getYear(), m, d); }
                catch (Exception ignored) {}
                working = working.replace(mMonthDay.group(0), " ");
            } else if (working.contains("글피")) {
                targetDate = baseDate.plusDays(3);
                working = working.replaceFirst("글피", " ");
            } else if (working.contains("모레") || working.contains("내일모레")) {
                targetDate = baseDate.plusDays(2);
                working = working.replaceFirst("내일모레|모레", " ");
            } else if (working.contains("내일")) {
                targetDate = baseDate.plusDays(1);
                working = working.replaceFirst("내일", " ");
            } else if (working.contains("오늘") || working.contains("금일")) {
                targetDate = baseDate;
                working = working.replaceFirst("오늘|금일", " ");
            }

            String[] dowNames = {"월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일"};
            DayOfWeek[] dows = {
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY
            };
            boolean nextWeek = working.contains("다음주") || working.contains("다음 주");
            if (nextWeek) working = working.replaceFirst("다음\\s*주", " ");
            for (int i = 0; i < dowNames.length; i++) {
                if (working.contains(dowNames[i])) {
                    int diff = dows[i].getValue() - baseDate.getDayOfWeek().getValue();
                    if (diff <= 0 || nextWeek) diff += 7;
                    targetDate = baseDate.plusDays(diff);
                    working = working.replaceFirst(dowNames[i], " ");
                    break;
                }
            }

            int startHour = 15;
            int startMin = 0;
            boolean timeFound = false;
            Integer endHour = null;
            Integer endMin = null;

            Pattern rangePat = Pattern.compile("(오전|아침|새벽|오후|저녁|밤|낮)?\\s*(\\d{1,2})시(?!간)(?:\\s*(\\d{1,2})분|반)?\\s*(?:부터|~|-)\\s*(오전|오후|저녁|밤)?\\s*(\\d{1,2})시(?!간)(?:\\s*(\\d{1,2})분|반)?(?:까지)?");
            Matcher mRange = rangePat.matcher(working);
            if (mRange.find()) {
                timeFound = true;
                String ampm1 = mRange.group(1);
                int h1 = Integer.parseInt(mRange.group(2));
                int min1 = mRange.group(3) != null ? Integer.parseInt(mRange.group(3)) : (mRange.group(0).contains("시반") || mRange.group(0).contains("시 반") ? 30 : 0);
                startHour = normalizeHour(ampm1, h1);
                startMin = min1;

                String ampm2 = mRange.group(4) != null ? mRange.group(4) : ampm1;
                int h2 = Integer.parseInt(mRange.group(5));
                int min2 = mRange.group(6) != null ? Integer.parseInt(mRange.group(6)) : 0;
                endHour = normalizeHour(ampm2, h2);
                if (endHour < startHour && h2 <= 12) endHour += 12;
                endMin = min2;
                working = working.replace(mRange.group(0), " ");
            } else {
                Pattern singleTimePat = Pattern.compile("(오전|아침|새벽|오후|저녁|밤|낮)?\\s*(\\d{1,2})시(?!간)(?:\\s*(\\d{1,2})분|\\s*(반))?(?:에)?");
                Matcher mSingle = singleTimePat.matcher(working);
                if (mSingle.find()) {
                    timeFound = true;
                    String ampm = mSingle.group(1);
                    int h = Integer.parseInt(mSingle.group(2));
                    int min = 0;
                    if (mSingle.group(3) != null) min = Integer.parseInt(mSingle.group(3));
                    else if (mSingle.group(4) != null) min = 30;
                    startHour = normalizeHour(ampm, h);
                    startMin = min;
                    working = working.replace(mSingle.group(0), " ");
                } else {
                    Pattern colonTime = Pattern.compile("(\\d{1,2}):(\\d{2})");
                    Matcher mColon = colonTime.matcher(working);
                    if (mColon.find()) {
                        timeFound = true;
                        startHour = Math.min(23, Integer.parseInt(mColon.group(1)));
                        startMin = Math.min(59, Integer.parseInt(mColon.group(2)));
                        working = working.replace(mColon.group(0), " ");
                    }
                }
            }

            if (!timeFound) {
                // 시각이 없으면 문맥 단어로 추정한다 (예: "아침밥" → 08:00)
                if (working.matches(".*(아침|조식|브런치).*")) startHour = working.contains("브런치") ? 11 : 8;
                else if (working.matches(".*(점심|중식|런치).*")) startHour = 12;
                else if (working.matches(".*(저녁|석식|디너).*")) startHour = 18;
                else if (working.contains("새벽")) startHour = 6;
                else if (working.matches(".*(밤|야식).*")) startHour = 21;
            }

            LocalTime sTime = LocalTime.of(Math.max(0, Math.min(23, startHour)), Math.max(0, Math.min(59, startMin)));
            LocalDateTime startDT = LocalDateTime.of(targetDate, sTime);
            LocalDateTime explicitEnd = null;
            if (endHour != null && endMin != null) {
                explicitEnd = LocalDateTime.of(targetDate,
                        LocalTime.of(Math.max(0, Math.min(23, endHour)), Math.max(0, Math.min(59, endMin))));
            }
            return buildParsed(raw, working, startDT, explicitEnd, "내장 파서 분석 완료");
        }

        /** 날짜·시각을 떼어 낸 나머지 문장에서 소요 시간, 장소, 제목을 뽑아 결과를 만든다. */
        private ParsedScheduleDTO buildParsed(String raw, String working, LocalDateTime startDT,
                                              LocalDateTime explicitEnd, String notePrefix) {
            int durationMin = 60;
            Matcher mDurHour = Pattern.compile("(\\d{1,2})시간(?:\\s*(반))?(?:\\s*동안)?").matcher(working);
            if (mDurHour.find()) {
                durationMin = Integer.parseInt(mDurHour.group(1)) * 60 + (mDurHour.group(2) != null ? 30 : 0);
                working = working.replace(mDurHour.group(0), " ");
            } else {
                Matcher mDurMin = Pattern.compile("(\\d{1,3})분\\s*동안").matcher(working);
                if (mDurMin.find()) {
                    durationMin = Math.max(1, Integer.parseInt(mDurMin.group(1)));
                    working = working.replace(mDurMin.group(0), " ");
                }
            }

            String location = "";
            Matcher mLoc = Pattern.compile("([가-힣A-Za-z0-9\\s]{2,25}?)에서\\b").matcher(working);
            if (mLoc.find()) {
                location = mLoc.group(1).trim();
                location = location.replaceAll("^(오늘|내일|모레|오전|오후|저녁|아침)\\s*", "").trim();
                working = working.replace(mLoc.group(0), " ");
            } else {
                Matcher mPlaceToken = Pattern.compile("([가-힣A-Za-z0-9]+\\s*(?:연구실|회의실\\s*[A-Za-z0-9]*|호관|실습실|도서관|센터|강당|카페|역))").matcher(working);
                if (mPlaceToken.find()) {
                    location = mPlaceToken.group(1).trim();
                    working = working.replaceFirst(Pattern.quote(mPlaceToken.group(0)) + "(?:에서|에)?", " ");
                }
            }

            String title = working.replaceAll("\\s+", " ").trim();
            title = title.replaceAll("^(에서|에|부터|까지|일정|등록|추가)\\s*", "").trim();
            title = title.replaceAll("\\s*(일정\\s*등록|추가해줘|등록해줘|잡아줘|예약해줘|알려줘|있음|하기)$", "").trim();
            title = tidyTitle(title);
            if (title.isEmpty()) {
                title = location.isEmpty() ? "새 스마트 일정" : location + " 미팅";
            }

            LocalDateTime endDT = (explicitEnd != null && explicitEnd.isAfter(startDT)) ? explicitEnd : startDT.plusMinutes(durationMin);

            String note = String.format("%s: %s %s (%s)", notePrefix,
                    startDT.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")),
                    startDT.format(DateTimeFormatter.ofPattern("HH:mm")),
                    location.isEmpty() ? "장소 미지정" : location);

            return new ParsedScheduleDTO(title, startDT, endDT, location,
                    "자연어 입력 원문: \"" + raw + "\"", raw, note);
        }

        private int normalizeHour(String ampm, int hour) {
            if (ampm != null) {
                if ((ampm.contains("오후") || ampm.contains("저녁") || ampm.contains("밤") || ampm.contains("낮")) && hour < 12) {
                    return hour + 12;
                }
                if ((ampm.contains("오전") || ampm.contains("아침") || ampm.contains("새벽")) && hour == 12) {
                    return 0;
                }
            } else {
                if (hour >= 1 && hour <= 6) return hour + 12;
            }
            return Math.max(0, Math.min(23, hour));
        }
    }

    /** Gemini 응답을 읽기 위한 최소 JSON 파서. 객체는 Map, 배열은 List, 숫자는 Double로 돌려준다. */
    static final class MiniJson {
        private final String s;
        private int i;

        private MiniJson(String s) {
            this.s = s;
        }

        static Object parse(String text) throws IOException {
            MiniJson p = new MiniJson(text);
            Object v = p.value();
            p.ws();
            if (p.i != p.s.length()) throw new IOException("JSON 뒤에 불필요한 문자");
            return v;
        }

        /** 키(String)와 인덱스(Integer)를 차례로 따라가 값을 찾는다. 없으면 null. */
        static Object path(Object node, Object... keys) {
            for (Object k : keys) {
                if (k instanceof String && node instanceof Map) node = ((Map<?, ?>) node).get(k);
                else if (k instanceof Integer && node instanceof List && ((List<?>) node).size() > (Integer) k) node = ((List<?>) node).get((Integer) k);
                else return null;
            }
            return node;
        }

        private void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private Object value() throws IOException {
            ws();
            if (i >= s.length()) throw new IOException("JSON이 끝남");
            char c = s.charAt(i);
            if (c == '{') {
                Map<String, Object> m = new LinkedHashMap<>();
                i++;
                ws();
                if (s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    ws();
                    String k = string();
                    ws();
                    expect(':');
                    m.put(k, value());
                    ws();
                    if (s.charAt(i) == ',') { i++; continue; }
                    expect('}');
                    return m;
                }
            }
            if (c == '[') {
                List<Object> l = new ArrayList<>();
                i++;
                ws();
                if (s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    l.add(value());
                    ws();
                    if (s.charAt(i) == ',') { i++; continue; }
                    expect(']');
                    return l;
                }
            }
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (st == i) throw new IOException("JSON 형식 오류 (위치 " + i + ")");
            return Double.parseDouble(s.substring(st, i));
        }

        private String string() throws IOException {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u': sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                    default: sb.append(e);
                }
            }
            throw new IOException("문자열이 닫히지 않음");
        }

        private void expect(char c) throws IOException {
            if (i >= s.length() || s.charAt(i) != c) throw new IOException("'" + c + "' 필요 (위치 " + i + ")");
            i++;
        }
    }

    /** 대시보드 갱신과 알림 검사를 1초마다 구동하는 Swing 타이머로, 테스트용 시각 이동(시뮬레이션) 기능도 제공한다. */
    public static class SystemTimer {
        private final javax.swing.Timer swingTimer;
        private boolean autoRefreshPaused = false;
        private Duration simulationOffset = Duration.ZERO;
        private final Runnable onTickCallback;

        public SystemTimer(Runnable onTickCallback) {
            this.onTickCallback = onTickCallback;
            this.swingTimer = new javax.swing.Timer(1000, e -> {
                if (onTickCallback != null) {
                    onTickCallback.run();
                }
            });
        }

        public void start() {
            if (!swingTimer.isRunning()) {
                swingTimer.start();
            }
        }

        /** 사용자가 원형 대시보드를 돌리는 동안 현재 시각 자동 추적을 멈춘다. */
        public void pauseAutoRefresh() {
            this.autoRefreshPaused = true;
        }

        /** 현재 시각 자동 추적을 다시 시작한다. */
        public void resumeAutoRefresh() {
            this.autoRefreshPaused = false;
            if (!swingTimer.isRunning()) {
                swingTimer.start();
            }
        }

        public boolean isAutoRefreshPaused() {
            return autoRefreshPaused;
        }

        /** @return 시뮬레이션 오프셋이 반영된 현재 일시 */
        public LocalDateTime now() {
            return LocalDateTime.now().plus(simulationOffset);
        }

        public void addSimulationMinutes(long minutes) {
            simulationOffset = simulationOffset.plusMinutes(minutes);
            if (onTickCallback != null) onTickCallback.run();
        }

        public void setSimulationTarget(LocalDateTime target) {
            simulationOffset = Duration.between(LocalDateTime.now(), target);
            if (onTickCallback != null) onTickCallback.run();
        }

        public void resetSimulationOffset() {
            simulationOffset = Duration.ZERO;
            if (onTickCallback != null) onTickCallback.run();
        }

        public boolean isSimulated() {
            return Math.abs(simulationOffset.toMinutes()) > 0;
        }
    }

    /** 화면과 저장소·파서 사이를 연결하며 기능 명세의 핵심 함수 6개를 구현하는 컨트롤러. */
    public static class ScheduleController {
        private final ScheduleRepository repository;
        private final DraftSessionManager draftManager;
        private final AIPromptParser aiParser;
        private final Set<String> firedNotificationKeys = new HashSet<>();
        private MainFrame mainFrame;

        public ScheduleController(ScheduleRepository repository, DraftSessionManager draftManager, AIPromptParser aiParser) {
            this.repository = repository;
            this.draftManager = draftManager;
            this.aiParser = aiParser;
        }

        public void setMainFrame(MainFrame mainFrame) {
            this.mainFrame = mainFrame;
        }

        public ScheduleRepository getRepository() {
            return repository;
        }

        public DraftSessionManager getDraftManager() {
            return draftManager;
        }

        /**
         * 자연어 문장을 분석해 일정 정보로 변환한다. 선택된 날짜를 기준일로 쓴다.
         *
         * @param promptText 예: "내일 오후 3시 회의실 A에서 팀 프로젝트 회의"
         * @return 제목, 시작/종료 일시, 장소, 설명을 담은 분석 결과
         */
        public ParsedScheduleDTO parseNaturalLanguagePrompt(String promptText) {
            LocalDate baseDate = (mainFrame != null) ? mainFrame.getSelectedDate() : LocalDate.now();
            return aiParser.extractScheduleData(promptText, baseDate, LocalDateTime.now());
        }

        /**
         * 일정을 저장하거나 작성 중인 내용을 임시 보관한다.
         *
         * @param scheduleData 저장할 일정
         * @param isDraft true면 검증 없이 임시 보관, false면 제목과 시간을 검증한 뒤 저장하고 임시 보관본을 지운다
         * @return 저장(또는 임시 보관)에 성공하면 true, 검증에 실패하면 false
         */
        public boolean saveOrUpdateSchedule(ScheduleDTO scheduleData, boolean isDraft) {
            if (scheduleData == null) return false;
            if (isDraft) {
                draftManager.saveDraft(scheduleData);
                return true;
            }
            if (scheduleData.title == null || scheduleData.title.trim().isEmpty()) {
                return false;
            }
            if (scheduleData.startDateTime == null || scheduleData.endDateTime == null) {
                return false;
            }
            if (!scheduleData.endDateTime.isAfter(scheduleData.startDateTime)) {
                return false;
            }
            repository.upsert(scheduleData);
            draftManager.clearDraft();
            if (mainFrame != null) {
                mainFrame.refreshAllViews();
            }
            return true;
        }

        /**
         * 하루 1,440분을 360도로 환산해 각 일정의 호 시작 각도와 중심각을 계산한다.
         *
         * @param targetDate 조회할 날짜
         * @param currentTime 진행 중 여부를 판단할 기준 시각
         * @return 일정별 각도, 색상, 진행 여부 목록
         */
        public List<CircularScheduleSegment> calculateCircularSegments(LocalDate targetDate, LocalTime currentTime) {
            List<ScheduleDTO> daySchedules = repository.findByDate(targetDate);
            List<CircularScheduleSegment> segments = new ArrayList<>();

            double currentMinutes = currentTime.getHour() * 60.0 + currentTime.getMinute() + currentTime.getSecond() / 60.0;
            double rotationOffsetDeg = ((currentMinutes - 720.0) / 1440.0) * 360.0;

            LocalDateTime targetNow = LocalDateTime.of(targetDate, currentTime);

            for (int i = 0; i < daySchedules.size(); i++) {
                ScheduleDTO s = daySchedules.get(i);
                LocalDateTime dayStart = targetDate.atStartOfDay();
                LocalDateTime dayEnd = targetDate.atTime(23, 59, 59);

                LocalDateTime effectiveStart = s.startDateTime.isBefore(dayStart) ? dayStart : s.startDateTime;
                LocalDateTime effectiveEnd = s.endDateTime.isAfter(dayEnd) ? dayEnd : s.endDateTime;

                double startMin = effectiveStart.getHour() * 60.0 + effectiveStart.getMinute();
                double endMin = effectiveEnd.getHour() * 60.0 + effectiveEnd.getMinute();
                double durationMin = Math.max(15.0, endMin - startMin);

                // Arc2D 기준 0시는 아래쪽(270°), 음수 sweep으로 시계 방향 진행
                double startAngle = 270.0 - (startMin / 1440.0) * 360.0;
                double sweepAngle = -(durationMin / 1440.0) * 360.0;

                boolean ongoing = s.isOngoingAt(targetNow);
                Color color = ongoing
                        ? PRIMARY_BLUE
                        : SCHEDULE_PALETTE[Math.abs(s.colorIndex) % SCHEDULE_PALETTE.length];

                segments.add(new CircularScheduleSegment(
                        s, startAngle, sweepAngle, rotationOffsetDeg, ongoing, false, color
                ));
            }
            return segments;
        }

        /**
         * [Refresh] 버튼을 누르면 자동 추적을 재개하고 원형 대시보드를 현재 시각 위치로 되돌린다.
         *
         * @param canvas 원형 대시보드 패널
         * @param timer 실시간 갱신 타이머
         */
        public void resyncDashboardToCurrentTime(CircularCanvasPanel canvas, SystemTimer timer) {
            if (timer != null) {
                timer.resumeAutoRefresh();
            }
            if (canvas != null) {
                canvas.animateResetToCurrentTime();
            }
            if (mainFrame != null) {
                mainFrame.updateSyncBannerState(false);
            }
        }

        /**
         * 알림 시각이 된 일정에 알림을 보낸다. 같은 알림은 한 번만 보내며, 반복 알림이면 다음 알림 시각을 갱신한다.
         *
         * @param currentDateTime 현재 일시 (타이머가 1초마다 전달)
         * @return 이번에 보낸 알림 수
         */
        public int checkAndDispatchNotifications(LocalDateTime currentDateTime) {
            List<ScheduleDTO> all = repository.findAll();
            int dispatchedCount = 0;
            LocalDateTime truncatedNow = currentDateTime.truncatedTo(ChronoUnit.MINUTES);

            for (ScheduleDTO s : all) {
                if (!s.notificationEnabled || s.nextNotificationTime == null) continue;
                LocalDateTime triggerMin = s.nextNotificationTime.truncatedTo(ChronoUnit.MINUTES);

                long diffMin = ChronoUnit.MINUTES.between(triggerMin, truncatedNow);
                String dedupKey = s.id + "_" + triggerMin.toString();

                if (diffMin >= 0 && diffMin <= 1 && !firedNotificationKeys.contains(dedupKey)) {
                    firedNotificationKeys.add(dedupKey);
                    dispatchedCount++;

                    if (mainFrame != null) {
                        mainFrame.dispatchNotificationUI(s);
                    }

                    if (s.repeatIntervalMinutes > 0) {
                        LocalDateTime nextTime = triggerMin.plusMinutes(s.repeatIntervalMinutes);
                        if (!nextTime.isAfter(s.endDateTime)) {
                            repository.updateNextNotificationTime(s.id, nextTime);
                        }
                    }
                }
            }
            return dispatchedCount;
        }

        /**
         * 한 번 보낸 알림 기록을 지워 같은 알림 시각에 다시 보낼 수 있게 한다 (알림 테스트 후 원상 복구용).
         *
         * @param scheduleId 일정 ID
         * @param triggerTime 알림 시각
         */
        public void forgetDispatchedNotification(String scheduleId, LocalDateTime triggerTime) {
            if (scheduleId == null || triggerTime == null) return;
            firedNotificationKeys.remove(scheduleId + "_" + triggerTime.truncatedTo(ChronoUnit.MINUTES));
        }

        /**
         * 지금 이후에 울릴 가장 가까운 알림 대상 일정을 찾는다.
         *
         * @param after 기준 일시
         * @return 다음 알림 일정 (없으면 null)
         */
        public ScheduleDTO findNextNotificationTarget(LocalDateTime after) {
            return repository.findAll().stream()
                    .filter(s -> s.notificationEnabled && s.nextNotificationTime != null)
                    .filter(s -> s.nextNotificationTime.isAfter(after))
                    .min(Comparator.comparing(s -> s.nextNotificationTime))
                    .orElse(null);
        }

        /**
         * 제목, 장소, 설명에 키워드가 들어간 일정을 대소문자 구분 없이 찾는다.
         *
         * @param keyword 검색어
         * @param startDate 검색 시작일 (null이면 제한 없음)
         * @param endDate 검색 종료일 (null이면 제한 없음)
         * @return 시작 시각 순으로 정렬된 검색 결과. 검색어가 비어 있으면 빈 목록
         */
        public List<ScheduleSummary> searchSchedulesByKeyword(String keyword, LocalDate startDate, LocalDate endDate) {
            if (keyword == null || keyword.trim().isEmpty()) {
                return Collections.emptyList();
            }
            String q = keyword.trim().toLowerCase(Locale.ROOT);
            LocalDate sDate = (startDate != null) ? startDate : LocalDate.of(2000, 1, 1);
            LocalDate eDate = (endDate != null) ? endDate : LocalDate.of(2099, 12, 31);

            return repository.findAll().stream()
                    .filter(s -> {
                        LocalDate d = s.startDateTime.toLocalDate();
                        return !d.isBefore(sDate) && !d.isAfter(eDate);
                    })
                    .filter(s -> (s.title != null && s.title.toLowerCase(Locale.ROOT).contains(q))
                            || (s.location != null && s.location.toLowerCase(Locale.ROOT).contains(q))
                            || (s.description != null && s.description.toLowerCase(Locale.ROOT).contains(q)))
                    .sorted(Comparator.comparing(s -> s.startDateTime))
                    .map(s -> new ScheduleSummary(s, keyword))
                    .collect(Collectors.toList());
        }
    }

    /** 둥근 모서리 배경과 테두리를 그리는 카드형 패널. */
    public static class RoundedCardPanel extends JPanel {
        private final int radius;
        private Color bgColor;
        private Color borderColor;
        private float borderWidth = 1.2f;
        private Color accentStripeColor = null;
        private boolean doubleFrame = false;

        public RoundedCardPanel(int radius, Color bgColor, Color borderColor) {
            this(radius, bgColor, borderColor, 1.2f, null, false);
        }

        public RoundedCardPanel(int radius, Color bgColor, Color borderColor,
                                float borderWidth, Color accentStripeColor, boolean doubleFrame) {
            this.radius = radius;
            this.bgColor = bgColor;
            this.borderColor = borderColor;
            this.borderWidth = borderWidth;
            this.accentStripeColor = accentStripeColor;
            this.doubleFrame = doubleFrame;
            setOpaque(false);
        }

        public void setCardColors(Color bg, Color border) {
            this.bgColor = bg;
            this.borderColor = border;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int inset = doubleFrame ? 2 : 0;

            if (doubleFrame && borderColor != null) {
                g2.setColor(new Color(borderColor.getRed(), borderColor.getGreen(), borderColor.getBlue(), 42));
                g2.setStroke(new BasicStroke(4.5f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, radius + 2, radius + 2);
            }

            if (bgColor != null) {
                g2.setColor(bgColor);
                g2.fillRoundRect(inset, inset, w - 1 - inset * 2, h - 1 - inset * 2, radius, radius);
            }

            if (accentStripeColor != null) {
                Shape oldClip = g2.getClip();
                g2.setClip(new RoundRectangle2D.Double(inset, inset, w - 1 - inset * 2, h - 1 - inset * 2, radius, radius));
                g2.setColor(accentStripeColor);
                g2.fillRect(inset, inset, 6, h - inset * 2);
                g2.setClip(oldClip);
            }

            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(borderWidth));
                g2.drawRoundRect(inset, inset, w - 1 - inset * 2, h - 1 - inset * 2, radius, radius);

                if (doubleFrame) {
                    g2.setColor(new Color(0x1E, 0x1B, 0x4B));
                    g2.setStroke(new BasicStroke(1.2f));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, radius + 2, radius + 2);
                }
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 마우스를 올리면 배경색이 바뀌는 둥근 버튼. */
    public static class ModernButton extends JButton {
        private Color normalBg;
        private Color hoverBg;
        private Color fgColor;
        private Color borderCol;
        private final int radius;
        private boolean hovered = false;

        public ModernButton(String text, Color normalBg, Color hoverBg, Color fgColor, Color borderCol, int radius) {
            super(text);
            this.normalBg = normalBg;
            this.hoverBg = hoverBg;
            this.fgColor = fgColor;
            this.borderCol = borderCol;
            this.radius = radius;
            setMargin(new Insets(0, 4, 0, 4));
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setForeground(fgColor);
            setFont(uiFont(Font.BOLD, 13));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        public void updateColors(Color normalBg, Color hoverBg, Color fgColor, Color borderCol) {
            this.normalBg = normalBg;
            this.hoverBg = hoverBg;
            this.fgColor = fgColor;
            this.borderCol = borderCol;
            setForeground(fgColor);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(hovered && isEnabled() ? hoverBg : normalBg);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (borderCol != null) {
                g2.setColor(borderCol);
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 선택 표시가 애니메이션으로 이동하는 [일 | 월 | 년] 보기 전환 버튼. */
    public static class AnimatedSegmentedControl extends JPanel {
        private final String[] labels = {"일", "월", "년"};
        private final String[] keys = {"DAY", "MONTH", "YEAR"};
        private int selectedIndex = 0;
        private double animatedIndex = 0.0;
        private javax.swing.Timer animTimer;
        private final JToggleButton[] toggleButtons = new JToggleButton[3];
        private final ButtonGroup buttonGroup = new ButtonGroup();
        private java.util.function.Consumer<String> onModeChanged;

        public AnimatedSegmentedControl(java.util.function.Consumer<String> onModeChanged) {
            this.onModeChanged = onModeChanged;
            setOpaque(false);
            setPreferredSize(new Dimension(156, 38));
            setLayout(new GridLayout(1, 3, 0, 0));
            setBorder(new EmptyBorder(4, 4, 4, 4));

            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                JToggleButton btn = new JToggleButton(labels[i]);
                btn.setFocusPainted(false);
                btn.setBorderPainted(false);
                btn.setContentAreaFilled(false);
                btn.setOpaque(false);
                btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                btn.setFont(uiFont(Font.BOLD, 13));
                btn.addActionListener(e -> selectIndex(idx, true));
                toggleButtons[i] = btn;
                buttonGroup.add(btn);
                add(btn);
            }
            toggleButtons[0].setSelected(true);
            updateLabelColors();
        }

        public void selectMode(String modeKey, boolean triggerCallback) {
            for (int i = 0; i < keys.length; i++) {
                if (keys[i].equals(modeKey)) {
                    selectIndex(i, triggerCallback);
                    break;
                }
            }
        }

        private void selectIndex(int targetIdx, boolean triggerCallback) {
            this.selectedIndex = targetIdx;
            toggleButtons[targetIdx].setSelected(true);
            updateLabelColors();

            if (animTimer != null && animTimer.isRunning()) animTimer.stop();
            final double startPos = animatedIndex;
            final double endPos = targetIdx;
            final long startTime = System.currentTimeMillis();
            final int durationMs = 220;

            animTimer = new javax.swing.Timer(12, e -> {
                double t = Math.min(1.0, (System.currentTimeMillis() - startTime) / (double) durationMs);
                double eased = 1.0 - Math.pow(1.0 - t, 3);
                animatedIndex = startPos + (endPos - startPos) * eased;
                repaint();
                if (t >= 1.0) {
                    animatedIndex = endPos;
                    ((javax.swing.Timer) e.getSource()).stop();
                }
            });
            animTimer.start();

            if (triggerCallback && onModeChanged != null) {
                onModeChanged.accept(keys[targetIdx]);
            }
        }

        private void updateLabelColors() {
            for (int i = 0; i < toggleButtons.length; i++) {
                toggleButtons[i].setForeground(i == selectedIndex ? PRIMARY_BLUE : TEXT_SECONDARY);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            g2.setColor(BG_SUBTLE);
            g2.fillRoundRect(0, 0, w, h, 12, 12);
            g2.setColor(BORDER_COLOR);
            g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);

            int pad = 4;
            double cellW = (w - pad * 2) / 3.0;
            int pillX = (int) Math.round(pad + animatedIndex * cellW);
            int pillW = (int) Math.round(cellW);
            int pillH = h - pad * 2;

            g2.setColor(new Color(0, 0, 0, 12));
            g2.fillRoundRect(pillX, pad + 1, pillW, pillH, 9, 9);
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(pillX, pad, pillW, pillH, 9, 9);
            g2.setColor(new Color(0xDC, 0xE3, 0xF0));
            g2.drawRoundRect(pillX, pad, pillW - 1, pillH - 1, 9, 9);

            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 내용 패널을 가로 또는 세로 방향 애니메이션으로 펼치고 접는 컨테이너. */
    public static class SmoothCollapsiblePanel extends JPanel {
        public enum Direction { HORIZONTAL, VERTICAL }

        private final JComponent content;
        private final Direction direction;
        private final int targetSize;
        private double progress = 1.0;
        private boolean expanded = true;
        private javax.swing.Timer timer;

        public SmoothCollapsiblePanel(JComponent content, Direction direction, int targetSize, boolean initiallyExpanded) {
            super(new BorderLayout());
            this.content = content;
            this.direction = direction;
            this.targetSize = targetSize;
            this.expanded = initiallyExpanded;
            this.progress = initiallyExpanded ? 1.0 : 0.0;
            setOpaque(false);
            if (initiallyExpanded) {
                add(content, BorderLayout.CENTER);
            }
        }

        public boolean isExpanded() {
            return expanded;
        }

        public void toggle() {
            setExpanded(!expanded, true);
        }

        public void setExpanded(boolean expand, boolean animate) {
            if (this.expanded == expand && (timer == null || !timer.isRunning())) return;
            this.expanded = expand;
            if (!animate) {
                this.progress = expand ? 1.0 : 0.0;
                removeAll();
                if (expand) add(content, BorderLayout.CENTER);
                revalidate();
                repaint();
                return;
            }

            if (expand && getComponentCount() == 0) {
                add(content, BorderLayout.CENTER);
            }

            if (timer != null && timer.isRunning()) timer.stop();
            final double startP = this.progress;
            final double endP = expand ? 1.0 : 0.0;
            final long startTime = System.currentTimeMillis();
            final int durationMs = 260;

            timer = new javax.swing.Timer(12, e -> {
                double t = Math.min(1.0, (System.currentTimeMillis() - startTime) / (double) durationMs);
                double eased = 1.0 - Math.pow(1.0 - t, 3);
                progress = startP + (endP - startP) * eased;
                revalidate();
                if (getParent() != null) {
                    getParent().revalidate();
                    getParent().repaint();
                }
                if (t >= 1.0) {
                    progress = endP;
                    if (!expanded) {
                        removeAll();
                    }
                    revalidate();
                    ((javax.swing.Timer) e.getSource()).stop();
                }
            });
            timer.start();
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = content.getPreferredSize();
            if (direction == Direction.HORIZONTAL) {
                int w = (int) Math.round(targetSize * progress);
                return new Dimension(w, d.height);
            } else {
                int h = (int) Math.round(targetSize * progress);
                return new Dimension(d.width, h);
            }
        }
    }

    /** 일정을 24시간 원형 시계 위의 호로 그리고, 마우스 드래그나 휠 회전으로 다른 시간대를 미리 보여 주는 대시보드 패널. */
    public static class CircularCanvasPanel extends JPanel {
        private final ScheduleController controller;
        private final SystemTimer systemTimer;
        private LocalDate currentDate = LocalDate.now();

        private double userRotationDeg = 0.0;
        private double targetRotationDeg = 0.0;
        private javax.swing.Timer smoothRotateTimer;

        private Point lastDragPoint = null;
        private double startDragAngle = 0.0;
        private CircularScheduleSegment hoveredSegment = null;
        private String highlightedScheduleId = null;
        private List<CircularScheduleSegment> currentSegments = new ArrayList<>();

        private final Runnable onUserRotateCallback;
        private final java.util.function.Consumer<ScheduleDTO> onScheduleClickCallback;

        public CircularCanvasPanel(ScheduleController controller, SystemTimer systemTimer,
                                   Runnable onUserRotateCallback,
                                   java.util.function.Consumer<ScheduleDTO> onScheduleClickCallback) {
            this.controller = controller;
            this.systemTimer = systemTimer;
            this.onUserRotateCallback = onUserRotateCallback;
            this.onScheduleClickCallback = onScheduleClickCallback;
            setOpaque(false);
            setPreferredSize(new Dimension(540, 440));
            initMouseInteraction();
        }

        public void setCurrentDate(LocalDate date) {
            this.currentDate = date;
            repaint();
        }

        public LocalDate getCurrentDate() {
            return currentDate;
        }

        public double getUserRotationDeg() {
            return userRotationDeg;
        }

        public void setHighlightedScheduleId(String scheduleId) {
            this.highlightedScheduleId = scheduleId;
            repaint();
        }

        /**
         * 자동 추적을 멈추고 지정한 일정이 위쪽에 오도록 회전한다.
         *
         * @param target 보여 줄 일정
         */
        public void smoothRotateToSchedule(ScheduleDTO target) {
            if (target == null || target.startDateTime == null) return;
            systemTimer.pauseAutoRefresh();
            if (onUserRotateCallback != null) onUserRotateCallback.run();

            int targetMin = target.startDateTime.getHour() * 60 + target.startDateTime.getMinute()
                    + (int) Math.min(30, ChronoUnit.MINUTES.between(target.startDateTime, target.endDateTime) / 2);
            double desiredDeg = ((targetMin - 720.0) / 1440.0) * 360.0;
            animateRotationTo(desiredDeg, null);
        }

        /** 회전 각도를 0으로 되돌려 현재 시각 기준 화면으로 복귀한다. */
        public void animateResetToCurrentTime() {
            highlightedScheduleId = null;
            animateRotationTo(0.0, () -> {
                repaint();
                // 되돌리는 애니메이션 중에 뜬 "타임라인 회전 중" 표시를 실시간 추적 상태로 되돌린다.
                if (controller.mainFrame != null) controller.mainFrame.updateSyncBannerState(false);
            });
        }

        private void animateRotationTo(double destDeg, Runnable onComplete) {
            if (smoothRotateTimer != null && smoothRotateTimer.isRunning()) {
                smoothRotateTimer.stop();
            }
            final double startDeg = this.userRotationDeg;
            final double delta = destDeg - startDeg;
            final long startTime = System.currentTimeMillis();
            final int durationMs = 380;

            smoothRotateTimer = new javax.swing.Timer(12, e -> {
                double t = Math.min(1.0, (System.currentTimeMillis() - startTime) / (double) durationMs);
                double eased = 1.0 - Math.pow(1.0 - t, 3);
                userRotationDeg = startDeg + delta * eased;
                targetRotationDeg = userRotationDeg;
                if (onUserRotateCallback != null) onUserRotateCallback.run();
                repaint();
                if (t >= 1.0) {
                    userRotationDeg = destDeg;
                    targetRotationDeg = destDeg;
                    ((javax.swing.Timer) e.getSource()).stop();
                    if (onComplete != null) onComplete.run();
                }
            });
            smoothRotateTimer.start();
        }

        /** @return 현재 회전 상태에서 위쪽(12시 방향)에 해당하는 시각 */
        public LocalTime getPreviewedTimeAtTop() {
            double shiftedMin = 720.0 + (userRotationDeg / 360.0) * 1440.0;
            int normMin = ((int) Math.round(shiftedMin) % 1440 + 1440) % 1440;
            return LocalTime.of(normMin / 60, normMin % 60);
        }

        /** @return 회전하지 않았으면 진행 중(없으면 다음) 일정, 회전 중이면 위쪽 시각에 가장 가까운 일정 */
        public ScheduleDTO getActiveOrPreviewSchedule() {
            List<ScheduleDTO> list = controller.getRepository().findByDate(currentDate);
            if (list.isEmpty()) return null;

            if (Math.abs(userRotationDeg) < 1.5 && !systemTimer.isAutoRefreshPaused()) {
                LocalDateTime now = LocalDateTime.of(currentDate, systemTimer.now().toLocalTime());
                for (ScheduleDTO s : list) {
                    if (s.isOngoingAt(now)) return s;
                }
                for (ScheduleDTO s : list) {
                    if (s.startDateTime.isAfter(now)) return s;
                }
                return list.get(list.size() - 1);
            } else {
                LocalTime previewTime = getPreviewedTimeAtTop();
                LocalDateTime pdt = LocalDateTime.of(currentDate, previewTime);
                ScheduleDTO best = null;
                long bestDist = Long.MAX_VALUE;
                for (ScheduleDTO s : list) {
                    if (s.isOngoingAt(pdt)) return s;
                    long dist = Math.abs(ChronoUnit.MINUTES.between(pdt, s.startDateTime));
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = s;
                    }
                }
                return best;
            }
        }

        /**
         * @param primary 기준 일정
         * @return 기준 일정 바로 다음에 시작하는 일정, 없으면 null
         */
        public ScheduleDTO getImmediateNextSchedule(ScheduleDTO primary) {
            if (primary == null) return null;
            List<ScheduleDTO> list = controller.getRepository().findByDate(currentDate);
            // 현재 일정이 끝난 뒤 시작하는 일정을 우선
            for (ScheduleDTO s : list) {
                if (!Objects.equals(s.id, primary.id) && !s.startDateTime.isBefore(primary.endDateTime)) {
                    return s;
                }
            }
            // 없으면 시간이 겹치더라도 더 늦게 시작하는 일정
            for (ScheduleDTO s : list) {
                if (!Objects.equals(s.id, primary.id) && s.startDateTime.isAfter(primary.startDateTime)) {
                    return s;
                }
            }
            return null;
        }

        private void initMouseInteraction() {
            MouseAdapter adapter = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    Point p = e.getPoint();
                    lastDragPoint = p;
                    startDragAngle = getAngleFromCenter(p);
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    Point p = e.getPoint();
                    for (CircularScheduleSegment seg : currentSegments) {
                        if ((seg.renderedArcShape != null && seg.renderedArcShape.contains(p))
                                || (seg.calloutCardBounds != null && seg.calloutCardBounds.contains(p))) {
                            if (onScheduleClickCallback != null) {
                                onScheduleClickCallback.accept(seg.schedule);
                            }
                            return;
                        }
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (lastDragPoint == null) return;
                    double currentAngle = getAngleFromCenter(e.getPoint());
                    double delta = currentAngle - startDragAngle;
                    if (delta > 180) delta -= 360;
                    if (delta < -180) delta += 360;

                    if (Math.abs(delta) > 0.4) {
                        systemTimer.pauseAutoRefresh();
                        userRotationDeg += delta;
                        targetRotationDeg = userRotationDeg;
                        startDragAngle = currentAngle;
                        if (onUserRotateCallback != null) {
                            onUserRotateCallback.run();
                        }
                        repaint();
                    }
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    Point p = e.getPoint();
                    CircularScheduleSegment found = null;
                    for (CircularScheduleSegment seg : currentSegments) {
                        if ((seg.renderedArcShape != null && seg.renderedArcShape.contains(p))
                                || (seg.calloutCardBounds != null && seg.calloutCardBounds.contains(p))) {
                            found = seg;
                            break;
                        }
                    }
                    if (found != hoveredSegment) {
                        hoveredSegment = found;
                        setCursor(found != null
                                ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                                : Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                        if (found != null) {
                            setToolTipText(String.format("<html><b>%s</b><br/>시간: %s<br/>장소: %s<br/><i>(클릭하여 상세 정보 및 수정/삭제)</i></html>",
                                    found.schedule.title, found.schedule.getTimeRangeText(),
                                    found.schedule.location.isEmpty() ? "미지정" : found.schedule.location));
                        } else {
                            setToolTipText("마우스 드래그 또는 휠 스크롤로 24시간 타임라인을 회전하여 다음 일정을 프리뷰할 수 있습니다.");
                        }
                        repaint();
                    }
                }

                @Override
                public void mouseWheelMoved(MouseWheelEvent e) {
                    systemTimer.pauseAutoRefresh();
                    targetRotationDeg += e.getPreciseWheelRotation() * 15.0;
                    userRotationDeg = targetRotationDeg;
                    if (onUserRotateCallback != null) {
                        onUserRotateCallback.run();
                    }
                    repaint();
                }
            };
            addMouseListener(adapter);
            addMouseMotionListener(adapter);
            addMouseWheelListener(adapter);
        }

        private double getAngleFromCenter(Point p) {
            double cx = getWidth() / 2.0;
            double cy = getHeight() / 2.0;
            return Math.toDegrees(Math.atan2(p.y - cy, p.x - cx));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            int w = getWidth();
            int h = getHeight();
            double cx = w / 2.0;
            double cy = h / 2.0 + 4.0;
            double outerTickRadius = Math.min(w, h) * 0.39;
            double ringRadius = outerTickRadius - 14.0;
            double innerCircleRadius = ringRadius - 14.0;

            LocalTime nowTime = systemTimer.now().toLocalTime();
            currentSegments = controller.calculateCircularSegments(currentDate, nowTime);

            // 15분 간격 눈금 (정각/6시간 단위는 더 길게)
            for (int i = 0; i < 96; i++) {
                double deg = 90.0 - (i / 96.0) * 360.0 + userRotationDeg;
                double rad = Math.toRadians(deg);
                boolean isMajorQuad = (i % 24 == 0);
                boolean isHour = (i % 4 == 0);

                double r1 = isMajorQuad ? outerTickRadius - 7 : (isHour ? outerTickRadius - 5 : outerTickRadius - 3);
                double r2 = isMajorQuad ? outerTickRadius + 3 : outerTickRadius;

                double x1 = cx + r1 * Math.cos(rad);
                double y1 = cy - r1 * Math.sin(rad);
                double x2 = cx + r2 * Math.cos(rad);
                double y2 = cy - r2 * Math.sin(rad);

                g2.setColor(isMajorQuad ? new Color(0x94, 0xA3, 0xB8) : new Color(0xCB, 0xD5, 0xE1));
                g2.setStroke(new BasicStroke(isMajorQuad ? 1.8f : (isHour ? 1.3f : 1.0f)));
                g2.draw(new Line2D.Double(x1, y1, x2, y2));
            }

            drawCardinalLabel(g2, cx, cy - outerTickRadius - 26, "12", "정오");
            drawCardinalLabel(g2, cx + outerTickRadius + 34, cy, "18", "저녁");
            drawCardinalLabel(g2, cx, cy + outerTickRadius + 28, "24", "자정");
            drawCardinalLabel(g2, cx - outerTickRadius - 34, cy, "06", "아침");

            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Double(cx - ringRadius, cy - ringRadius, ringRadius * 2, ringRadius * 2));

            g2.setColor(new Color(0xF1, 0xF5, 0xF9));
            g2.setStroke(new BasicStroke(11f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Ellipse2D.Double(cx - ringRadius, cy - ringRadius, ringRadius * 2, ringRadius * 2));

            g2.setColor(new Color(0xE2, 0xE8, 0xF0));
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new Ellipse2D.Double(cx - innerCircleRadius, cy - innerCircleRadius, innerCircleRadius * 2, innerCircleRadius * 2));

            ScheduleDTO activeOrPreview = getActiveOrPreviewSchedule();
            ScheduleDTO nextAfterActive = getImmediateNextSchedule(activeOrPreview);

            CircularScheduleSegment primarySeg = null;
            CircularScheduleSegment secondarySeg = null;
            for (CircularScheduleSegment seg : currentSegments) {
                if (activeOrPreview != null && Objects.equals(seg.schedule.id, activeOrPreview.id)) {
                    primarySeg = seg;
                }
                if (nextAfterActive != null && Objects.equals(seg.schedule.id, nextAfterActive.id)) {
                    secondarySeg = seg;
                }
            }
            if (primarySeg == null && !currentSegments.isEmpty()) {
                primarySeg = currentSegments.get(0);
                ScheduleDTO fallbackNext = getImmediateNextSchedule(primarySeg.schedule);
                for (CircularScheduleSegment seg : currentSegments) {
                    if (fallbackNext != null && Objects.equals(seg.schedule.id, fallbackNext.id)) {
                        secondarySeg = seg;
                        break;
                    }
                }
            }

            Color nextTealColor = new Color(0x0D, 0x94, 0x88);
            Color currentOuterBorderColor = new Color(0x1E, 0x1B, 0x4B);

            for (CircularScheduleSegment seg : currentSegments) {
                double shiftedStartAngle = seg.rawStartAngleDeg + userRotationDeg;
                Arc2D.Double arc = new Arc2D.Double(
                        cx - ringRadius, cy - ringRadius,
                        ringRadius * 2, ringRadius * 2,
                        shiftedStartAngle, seg.sweepAngleDeg, Arc2D.OPEN
                );

                boolean isPrimary = (seg == primarySeg);
                boolean isSecondary = (seg == secondarySeg);
                boolean isHoveredOrHighlighted = Objects.equals(seg.schedule.id, highlightedScheduleId) || seg == hoveredSegment;

                if (isPrimary) {
                    g2.setColor(new Color(PRIMARY_BLUE.getRed(), PRIMARY_BLUE.getGreen(), PRIMARY_BLUE.getBlue(), 55));
                    g2.setStroke(new BasicStroke(21f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);

                    g2.setColor(currentOuterBorderColor);
                    g2.setStroke(new BasicStroke(16.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);

                    g2.setColor(Color.WHITE);
                    g2.setStroke(new BasicStroke(13.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);

                    g2.setColor(PRIMARY_BLUE);
                    g2.setStroke(new BasicStroke(9.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);

                    double startRad = Math.toRadians(shiftedStartAngle);
                    double endRad = Math.toRadians(shiftedStartAngle + seg.sweepAngleDeg);
                    double sx = cx + ringRadius * Math.cos(startRad);
                    double sy = cy - ringRadius * Math.sin(startRad);
                    double ex = cx + ringRadius * Math.cos(endRad);
                    double ey = cy - ringRadius * Math.sin(endRad);

                    g2.setColor(Color.WHITE);
                    g2.fill(new Ellipse2D.Double(sx - 4.2, sy - 4.2, 8.4, 8.4));
                    g2.fill(new Ellipse2D.Double(ex - 4.2, ey - 4.2, 8.4, 8.4));
                    g2.setColor(currentOuterBorderColor);
                    g2.setStroke(new BasicStroke(2.2f));
                    g2.draw(new Ellipse2D.Double(sx - 4.2, sy - 4.2, 8.4, 8.4));
                    g2.draw(new Ellipse2D.Double(ex - 4.2, ey - 4.2, 8.4, 8.4));
                } else if (isSecondary) {
                    g2.setColor(new Color(0x0D, 0x94, 0x88, 42));
                    g2.setStroke(new BasicStroke(16.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);

                    g2.setColor(new Color(0x0F, 0x76, 0x6E));
                    g2.setStroke(new BasicStroke(12.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);

                    g2.setColor(nextTealColor);
                    g2.setStroke(new BasicStroke(9.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);
                } else {
                    if (isHoveredOrHighlighted) {
                        g2.setColor(new Color(PRIMARY_BLUE.getRed(), PRIMARY_BLUE.getGreen(), PRIMARY_BLUE.getBlue(), 40));
                        g2.setStroke(new BasicStroke(16f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g2.draw(arc);
                    }
                    LocalDateTime refNow = LocalDateTime.of(currentDate, nowTime);
                    boolean isPast = seg.schedule.endDateTime.isBefore(refNow);
                    Color otherCol = isHoveredOrHighlighted
                            ? PRIMARY_BLUE
                            : (isPast ? new Color(0xCB, 0xD5, 0xE1) : new Color(0x8D, 0x99, 0xAE));
                    g2.setColor(otherCol);
                    g2.setStroke(new BasicStroke(isHoveredOrHighlighted ? 11.0f : 9.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(arc);
                }

                seg.renderedArcShape = new BasicStroke(22f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(arc);
            }

            double nowMinutes = nowTime.getHour() * 60.0 + nowTime.getMinute();
            double nowAngleDeg = 270.0 - (nowMinutes / 1440.0) * 360.0 + userRotationDeg;
            double nowRad = Math.toRadians(nowAngleDeg);
            double markerX = cx + ringRadius * Math.cos(nowRad);
            double markerY = cy - ringRadius * Math.sin(nowRad);
            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Double(markerX - 5.5, markerY - 5.5, 11, 11));
            g2.setColor( DANGER_RED );
            g2.setStroke(new BasicStroke(2.6f));
            g2.draw(new Ellipse2D.Double(markerX - 5.5, markerY - 5.5, 11, 11));

            drawScheduleLegendBar(g2, cx, h - 14);

            g2.setFont(uiFont(Font.PLAIN, 11));
            g2.setColor(TEXT_MUTED);
            String centerCaption = systemTimer.isAutoRefreshPaused()
                    ? String.format("탐색 기준 %s (드래그/휠 회전)", getPreviewedTimeAtTop().format(DateTimeFormatter.ofPattern("HH:mm")))
                    : "24시간 타임라인 (현재 vs 다음 일정 구분)";
            FontMetrics fmCap = g2.getFontMetrics();
            g2.drawString(centerCaption, (int) (cx - fmCap.stringWidth(centerCaption) / 2.0), (int) (cy + 11));

            if (currentSegments.isEmpty()) {
                drawEmptyStateInsideCircle(g2, cx, cy);
            } else if (primarySeg != null) {
                double card1W = Math.min(242, innerCircleRadius * 1.50);
                double card1H = 86;
                double card1X = cx - card1W / 2.0;
                double card1Y = cy - innerCircleRadius * 0.67;

                double pMidAngle = Math.toRadians(primarySeg.rawStartAngleDeg + userRotationDeg + primarySeg.sweepAngleDeg / 2.0);
                double pArcX = cx + innerCircleRadius * Math.cos(pMidAngle);
                double pArcY = cy - innerCircleRadius * Math.sin(pMidAngle);

                g2.setColor(PRIMARY_BLUE);
                g2.setStroke(new BasicStroke(2.0f));
                g2.draw(new Line2D.Double(cx, card1Y, pArcX, pArcY));
                g2.setColor(Color.WHITE);
                g2.fill(new Ellipse2D.Double(pArcX - 4, pArcY - 4, 8, 8));
                g2.setColor(currentOuterBorderColor);
                g2.setStroke(new BasicStroke(2.0f));
                g2.draw(new Ellipse2D.Double(pArcX - 4, pArcY - 4, 8, 8));

                String badgeText = systemTimer.isAutoRefreshPaused()
                        ? "▣ 회전 프리뷰 일정"
                        : (primarySeg.isOngoing ? "▣ 현재 진행 일정" : "▣ 현재 기준 일정");
                drawInnerScheduleCard(g2, primarySeg, card1X, card1Y, card1W, card1H,
                        PRIMARY_LIGHT_BG, PRIMARY_BLUE, badgeText, true);

                if (secondarySeg != null) {
                    double card2W = Math.min(224, innerCircleRadius * 1.38);
                    double card2H = 74;
                    double card2X = cx - card2W / 2.0;
                    double card2Y = cy + innerCircleRadius * 0.19;

                    double sMidAngle = Math.toRadians(secondarySeg.rawStartAngleDeg + userRotationDeg + secondarySeg.sweepAngleDeg / 2.0);
                    double sArcX = cx + innerCircleRadius * Math.cos(sMidAngle);
                    double sArcY = cy - innerCircleRadius * Math.sin(sMidAngle);

                    double startLineX = (sArcX >= cx) ? (card2X + card2W) : card2X;
                    double startLineY = card2Y + card2H / 2.0;
                    double elbowX = (sArcX >= cx) ? Math.min(sArcX, startLineX + 18) : Math.max(sArcX, startLineX - 18);

                    Stroke prevStroke = g2.getStroke();
                    g2.setColor(nextTealColor);
                    g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                            10.0f, new float[]{4.0f, 3.0f}, 0.0f));
                    Path2D.Double pointerPath = new Path2D.Double();
                    pointerPath.moveTo(startLineX, startLineY);
                    pointerPath.lineTo(elbowX, startLineY);
                    pointerPath.lineTo(sArcX, sArcY);
                    g2.draw(pointerPath);
                    g2.setStroke(prevStroke);

                    g2.setColor(nextTealColor);
                    g2.fill(new Ellipse2D.Double(sArcX - 3.5, sArcY - 3.5, 7, 7));

                    long gapMin = ChronoUnit.MINUTES.between(primarySeg.schedule.endDateTime, secondarySeg.schedule.startDateTime);
                    String nextBadge = gapMin > 0
                            ? String.format("⏭ 바로 다음 일정 (종료 %s 후)", MainFrame.formatDurationKor(gapMin))
                            : "⏭ 바로 다음 일정 (직후 이어짐)";

                    drawInnerScheduleCard(g2, secondarySeg, card2X, card2Y, card2W, card2H,
                            new Color(0xF0, 0xFD, 0xFA), nextTealColor, nextBadge, false);
                }
            }

            g2.dispose();
        }

        private void drawScheduleLegendBar(Graphics2D g2, double cx, double y) {
            g2.setFont(uiFont(Font.BOLD, 11));
            String item1 = "▣ 현재 일정(이중 테두리)";
            String item2 = "● 바로 다음 일정";
            String item3 = "● 이후/완료 일정";
            FontMetrics fm = g2.getFontMetrics();
            int gap = 16;
            int totalW = fm.stringWidth(item1) + fm.stringWidth(item2) + fm.stringWidth(item3) + gap * 2;
            int startX = (int) Math.round(cx - totalW / 2.0);

            g2.setColor(PRIMARY_BLUE);
            g2.drawString(item1, startX, (int) y);
            startX += fm.stringWidth(item1) + gap;

            g2.setColor(new Color(0x0D, 0x94, 0x88));
            g2.drawString(item2, startX, (int) y);
            startX += fm.stringWidth(item2) + gap;

            g2.setColor(TEXT_MUTED);
            g2.drawString(item3, startX, (int) y);
        }

        private void drawCardinalLabel(Graphics2D g2, double x, double y, String numStr, String korLabel) {
            g2.setFont(uiFont(Font.BOLD, 16));
            g2.setColor(TEXT_PRIMARY);
            FontMetrics fm1 = g2.getFontMetrics();
            g2.drawString(numStr, (int) (x - fm1.stringWidth(numStr) / 2.0), (int) (y - 2));

            g2.setFont(uiFont(Font.PLAIN, 11));
            g2.setColor(TEXT_MUTED);
            FontMetrics fm2 = g2.getFontMetrics();
            g2.drawString(korLabel, (int) (x - fm2.stringWidth(korLabel) / 2.0), (int) (y + 13));
        }

        private void drawInnerScheduleCard(Graphics2D g2, CircularScheduleSegment seg,
                                           double x, double y, double w, double h,
                                           Color bg, Color border, String statusBadge, boolean isPrimary) {
            RoundRectangle2D.Double rect = new RoundRectangle2D.Double(x, y, w, h, 18, 18);
            seg.calloutCardBounds = rect.getBounds2D();

            boolean hovered = (seg == hoveredSegment) || Objects.equals(seg.schedule.id, highlightedScheduleId);

            if (isPrimary) {
                g2.setColor(new Color(PRIMARY_BLUE.getRed(), PRIMARY_BLUE.getGreen(), PRIMARY_BLUE.getBlue(), 42));
                g2.fill(new RoundRectangle2D.Double(x - 3, y - 3, w + 6, h + 6, 22, 22));

                g2.setColor(hovered ? new Color(0xE0, 0xE7, 0xFF) : bg);
                g2.fill(rect);

                g2.setColor(new Color(0x1E, 0x1B, 0x4B));
                g2.setStroke(new BasicStroke(3.4f));
                g2.draw(new RoundRectangle2D.Double(x - 1.2, y - 1.2, w + 2.4, h + 2.4, 20, 20));

                g2.setColor(PRIMARY_BLUE);
                g2.setStroke(new BasicStroke(2.2f));
                g2.draw(rect);

                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(1.0f));
                g2.draw(new RoundRectangle2D.Double(x + 2.2, y + 2.2, w - 4.4, h - 4.4, 14, 14));
            } else {
                g2.setColor(hovered ? new Color(0xCC, 0xFB, 0xF1) : bg);
                g2.fill(rect);
                g2.setColor(border);
                g2.setStroke(new BasicStroke(hovered ? 2.2f : 1.6f));
                g2.draw(rect);
            }

            double curY = y + (isPrimary ? 21 : 19);
            if (statusBadge != null) {
                g2.setFont(uiFont(Font.BOLD, 11));
                FontMetrics fmB = g2.getFontMetrics();
                int bw = fmB.stringWidth(statusBadge) + 16;
                int bh = 18;
                double bx = x + (w - bw) / 2.0;
                double by = curY - 13;

                if (isPrimary) {
                    g2.setColor(PRIMARY_BLUE);
                    g2.fill(new RoundRectangle2D.Double(bx, by, bw, bh, 10, 10));
                    g2.setColor(Color.WHITE);
                } else {
                    g2.setColor(new Color(0xCC, 0xFB, 0xF1));
                    g2.fill(new RoundRectangle2D.Double(bx, by, bw, bh, 10, 10));
                    g2.setColor(new Color(0x0F, 0x76, 0x6E));
                }
                g2.drawString(statusBadge, (int) (x + (w - fmB.stringWidth(statusBadge)) / 2.0), (int) curY);
                curY += (isPrimary ? 21 : 19);
            }

            g2.setFont(uiFont(Font.BOLD, isPrimary ? 13 : 12));
            g2.setColor(isPrimary ? PRIMARY_BLUE : new Color(0x0F, 0x76, 0x6E));
            String timeTxt = seg.schedule.getShortTimeRangeText();
            FontMetrics fmT = g2.getFontMetrics();
            g2.drawString(timeTxt, (int) (x + (w - fmT.stringWidth(timeTxt)) / 2.0), (int) curY);

            curY += (isPrimary ? 22 : 20);
            g2.setFont(uiFont(Font.BOLD, isPrimary ? 15 : 13));
            g2.setColor(TEXT_PRIMARY);
            String title = ellipsize(seg.schedule.title, g2.getFontMetrics(), (int) w - 24);
            FontMetrics fmTitle = g2.getFontMetrics();
            g2.drawString(title, (int) (x + (w - fmTitle.stringWidth(title)) / 2.0), (int) curY);
        }

        private void drawEmptyStateInsideCircle(Graphics2D g2, double cx, double cy) {
            double w = 220, h = 72;
            RoundRectangle2D.Double rect = new RoundRectangle2D.Double(cx - w / 2, cy - h - 10, w, h, 16, 16);
            g2.setColor(BG_SUBTLE);
            g2.fill(rect);
            g2.setColor(BORDER_COLOR);
            g2.draw(rect);

            g2.setFont(uiFont(Font.BOLD, 13));
            g2.setColor(TEXT_SECONDARY);
            String msg1 = "등록된 금일 일정이 없습니다";
            FontMetrics fm1 = g2.getFontMetrics();
            g2.drawString(msg1, (int) (cx - fm1.stringWidth(msg1) / 2.0), (int) (cy - h + 22));

            g2.setFont(uiFont(Font.PLAIN, 11));
            g2.setColor(TEXT_MUTED);
            String msg2 = "우측 하단 버튼으로 새 일정을 추가하세요";
            FontMetrics fm2 = g2.getFontMetrics();
            g2.drawString(msg2, (int) (cx - fm2.stringWidth(msg2) / 2.0), (int) (cy - h + 44));
        }
    }

    private static String ellipsize(String text, FontMetrics fm, int maxWidth) {
        if (text == null) return "";
        if (fm.stringWidth(text) <= maxWidth) return text;
        String ellipsis = "...";
        int len = text.length();
        while (len > 1 && fm.stringWidth(text.substring(0, len) + ellipsis) > maxWidth) {
            len--;
        }
        return text.substring(0, len) + ellipsis;
    }

    /** 클릭하면 날짜를 선택하고 더블 클릭하면 일간 원형 대시보드로 전환하는 6x7 격자 월간 달력. */
    public static class MonthCalendarPanel extends JPanel {
        private final ScheduleController controller;
        private YearMonth currentYearMonth;
        private LocalDate selectedDate;
        private final JLabel lblMonthTitle;
        private final JPanel gridPanel;
        private final java.util.function.Consumer<LocalDate> onSingleClickDate;
        private final java.util.function.Consumer<LocalDate> onDoubleClickDate;

        public MonthCalendarPanel(ScheduleController controller, LocalDate initialDate,
                                  java.util.function.Consumer<LocalDate> onSingleClickDate,
                                  java.util.function.Consumer<LocalDate> onDoubleClickDate) {
            super(new BorderLayout(0, 14));
            this.controller = controller;
            this.selectedDate = initialDate;
            this.currentYearMonth = YearMonth.from(initialDate);
            this.onSingleClickDate = onSingleClickDate;
            this.onDoubleClickDate = onDoubleClickDate;

            setBackground(Color.WHITE);
            setBorder(new EmptyBorder(18, 28, 22, 28));

            JPanel header = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 4));
            header.setOpaque(false);

            JButton btnPrevYear = createCircleNavButton("«", "이전 연도");
            JButton btnPrevMonth = createCircleNavButton("‹", "이전 달");
            lblMonthTitle = new JLabel("", SwingConstants.CENTER);
            lblMonthTitle.setFont(uiFont(Font.BOLD, 24));
            lblMonthTitle.setForeground(TEXT_PRIMARY);
            lblMonthTitle.setBorder(new EmptyBorder(0, 14, 0, 14));

            JButton btnNextMonth = createCircleNavButton("›", "다음 달");
            JButton btnNextYear = createCircleNavButton("»", "다음 연도");

            btnPrevYear.addActionListener(e -> changeMonth(currentYearMonth.minusYears(1)));
            btnPrevMonth.addActionListener(e -> changeMonth(currentYearMonth.minusMonths(1)));
            btnNextMonth.addActionListener(e -> changeMonth(currentYearMonth.plusMonths(1)));
            btnNextYear.addActionListener(e -> changeMonth(currentYearMonth.plusYears(1)));

            header.add(btnPrevYear);
            header.add(btnPrevMonth);
            header.add(lblMonthTitle);
            header.add(btnNextMonth);
            header.add(btnNextYear);

            add(header, BorderLayout.NORTH);

            JPanel calendarContainer = new JPanel(new BorderLayout(0, 0));
            calendarContainer.setOpaque(false);

            JPanel dowHeader = new JPanel(new GridLayout(1, 7, 0, 0));
            dowHeader.setBackground(Color.WHITE);
            dowHeader.setBorder(new MatteBorder(0, 0, 2, 0, BORDER_COLOR));
            String[] dows = {"일", "월", "화", "수", "목", "금", "토"};
            for (int i = 0; i < 7; i++) {
                JLabel lbl = new JLabel(dows[i], SwingConstants.CENTER);
                lbl.setFont(uiFont(Font.BOLD, 15));
                lbl.setBorder(new EmptyBorder(10, 0, 10, 0));
                if (i == 0) lbl.setForeground(SUNDAY_RED);
                else if (i == 6) lbl.setForeground(SATURDAY_BLUE);
                else lbl.setForeground(TEXT_PRIMARY);
                dowHeader.add(lbl);
            }
            calendarContainer.add(dowHeader, BorderLayout.NORTH);

            gridPanel = new JPanel(new GridLayout(6, 7, 0, 0));
            gridPanel.setBackground(BORDER_COLOR);
            calendarContainer.add(gridPanel, BorderLayout.CENTER);

            add(calendarContainer, BorderLayout.CENTER);
            rebuildCalendarGrid();
        }

        private JButton createCircleNavButton(String symbol, String tooltip) {
            JButton btn = new JButton(symbol) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(getModel().isRollover() ? new Color(0xDC, 0xE3, 0xED) : new Color(0xE8, 0xEC, 0xF2));
                    g2.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
                    g2.setColor(new Color(0xD0, 0xD7, 0xE2));
                    g2.drawOval(0, 0, getWidth() - 1, getHeight() - 1);
                    g2.dispose();
                    super.paintComponent(g);
                }
            };
            btn.setPreferredSize(new Dimension(38, 38));
            btn.setMargin(new Insets(0, 0, 0, 0));
            btn.setFont(uiFont(Font.BOLD, 16));
            btn.setForeground(TEXT_PRIMARY);
            btn.setContentAreaFilled(false);
            btn.setBorderPainted(false);
            btn.setFocusPainted(false);
            btn.setToolTipText(tooltip);
            btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            return btn;
        }

        public void setSelectedDate(LocalDate date) {
            this.selectedDate = date;
            this.currentYearMonth = YearMonth.from(date);
            rebuildCalendarGrid();
        }

        private void changeMonth(YearMonth ym) {
            this.currentYearMonth = ym;
            rebuildCalendarGrid();
        }

        public void rebuildCalendarGrid() {
            lblMonthTitle.setText(String.format("%d년 %d월", currentYearMonth.getYear(), currentYearMonth.getMonthValue()));
            gridPanel.removeAll();

            LocalDate firstOfMonth = currentYearMonth.atDay(1);
            int startOffset = firstOfMonth.getDayOfWeek().getValue() % 7;
            LocalDate startDate = firstOfMonth.minusDays(startOffset);

            for (int i = 0; i < 42; i++) {
                LocalDate cellDate = startDate.plusDays(i);
                boolean inMonth = YearMonth.from(cellDate).equals(currentYearMonth);
                List<ScheduleDTO> daySchedules = controller.getRepository().findByDate(cellDate);
                DayCellButton cell = new DayCellButton(cellDate, inMonth, cellDate.equals(selectedDate), daySchedules);
                gridPanel.add(cell);
            }
            gridPanel.revalidate();
            gridPanel.repaint();
        }

        private class DayCellButton extends JPanel {
            private final LocalDate date;
            private final boolean inCurrentMonth;
            private final boolean isHighlightedDay;
            private final List<ScheduleDTO> schedules;
            private boolean hovered = false;

            public DayCellButton(LocalDate date, boolean inCurrentMonth, boolean isHighlightedDay, List<ScheduleDTO> schedules) {
                this.date = date;
                this.inCurrentMonth = inCurrentMonth;
                this.isHighlightedDay = isHighlightedDay;
                this.schedules = schedules;
                setBackground(inCurrentMonth ? Color.WHITE : new Color(0xF8, 0xFA, 0xFC));
                setBorder(new MatteBorder(0, 0, 1, 1, new Color(0xE8, 0xEE, 0xF5)));
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setToolTipText(date.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일"))
                        + " (클릭: 우측 브리핑 열람 / 더블클릭: 24시간 원형 대시보드로 이동)");

                addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseEntered(MouseEvent e) {
                        hovered = true;
                        repaint();
                    }

                    @Override
                    public void mouseExited(MouseEvent e) {
                        hovered = false;
                        repaint();
                    }

                    @Override
                    public void mouseClicked(MouseEvent e) {
                        selectedDate = date;
                        rebuildCalendarGrid();
                        if (e.getClickCount() >= 2) {
                            if (onDoubleClickDate != null) onDoubleClickDate.accept(date);
                        } else {
                            if (onSingleClickDate != null) onSingleClickDate.accept(date);
                        }
                    }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);

                int w = getWidth();
                int h = getHeight();

                if (hovered) {
                    g2.setColor(new Color(0xF1, 0xF5, 0xFF));
                    g2.fillRect(0, 0, w, h);
                }

                String dayStr = String.valueOf(date.getDayOfMonth());
                int circleR = 16;
                int cx = w / 2;
                int cy = 21;

                if (isHighlightedDay) {
                    g2.setColor(INDIGO_PURPLE);
                    g2.fillOval(cx - circleR, cy - circleR, circleR * 2, circleR * 2);
                    g2.setFont(uiFont(Font.BOLD, 15));
                    g2.setColor(Color.WHITE);
                } else {
                    g2.setFont(uiFont(Font.PLAIN, 15));
                    if (!inCurrentMonth) {
                        g2.setColor(new Color(0xB0, 0xB8, 0xC4));
                    } else if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                        g2.setColor(SUNDAY_RED);
                    } else if (date.getDayOfWeek() == DayOfWeek.SATURDAY) {
                        g2.setColor(SATURDAY_BLUE);
                    } else {
                        g2.setColor(TEXT_PRIMARY);
                    }
                }
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(dayStr, cx - fm.stringWidth(dayStr) / 2, cy + fm.getAscent() / 2 - 2);

                int curY = cy + 20;
                if (isHighlightedDay || !schedules.isEmpty()) {
                    if (isHighlightedDay) {
                        String todayLabel = "오늘";
                        g2.setFont(uiFont(Font.BOLD, 11));
                        FontMetrics fmT = g2.getFontMetrics();
                        int badgeDiameter = 17;
                        int totalW = fmT.stringWidth(todayLabel) + 4 + (schedules.isEmpty() ? 0 : badgeDiameter);
                        int startX = cx - totalW / 2;

                        g2.setColor(new Color(0x47, 0x55, 0x69));
                        g2.drawString(todayLabel, startX, curY + 11);

                        if (!schedules.isEmpty()) {
                            int bx = startX + fmT.stringWidth(todayLabel) + 4;
                            g2.setColor(new Color(0x3B, 0x34, 0x86));
                            g2.fillOval(bx, curY - 2, badgeDiameter, badgeDiameter);
                            g2.setColor(Color.WHITE);
                            g2.setFont(uiFont(Font.BOLD, 10));
                            String cnt = String.valueOf(schedules.size());
                            FontMetrics fmC = g2.getFontMetrics();
                            g2.drawString(cnt, bx + (badgeDiameter - fmC.stringWidth(cnt)) / 2, curY + 10);
                        }
                        curY += 20;
                    }

                    int maxPills = Math.max(0, (h - curY - 3) / 18);
                    for (int i = 0; i < Math.min(schedules.size(), maxPills); i++) {
                        ScheduleDTO s = schedules.get(i);
                        Color pillColor = SCHEDULE_PALETTE[Math.abs(s.colorIndex) % SCHEDULE_PALETTE.length];
                        g2.setColor(new Color(pillColor.getRed(), pillColor.getGreen(), pillColor.getBlue(), 28));
                        g2.fillRoundRect(6, curY, w - 12, 16, 6, 6);
                        g2.setColor(pillColor);
                        g2.fillRoundRect(6, curY, 3, 16, 2, 2);

                        g2.setFont(uiFont(Font.PLAIN, 10));
                        g2.setColor(TEXT_PRIMARY);
                        String pillTxt = s.startDateTime.format(DateTimeFormatter.ofPattern("HH:mm")) + " " + s.title;
                        pillTxt = ellipsize(pillTxt, g2.getFontMetrics(), w - 20);
                        g2.drawString(pillTxt, 12, curY + 12);
                        curY += 18;
                    }
                }

                g2.dispose();
            }
        }
    }

    /** 12개월 미니 달력으로 연간 일정 분포를 보여 주는 연간 보기. */
    public static class YearCalendarPanel extends JPanel {
        private final ScheduleController controller;
        private int currentYear;
        private final JLabel lblYearTitle;
        private final JPanel monthsGrid;
        private final java.util.function.Consumer<LocalDate> onSelectDateToDayView;
        private final java.util.function.Consumer<YearMonth> onSelectMonthView;

        public YearCalendarPanel(ScheduleController controller, int initialYear,
                                 java.util.function.Consumer<LocalDate> onSelectDateToDayView,
                                 java.util.function.Consumer<YearMonth> onSelectMonthView) {
            super(new BorderLayout(0, 12));
            this.controller = controller;
            this.currentYear = initialYear;
            this.onSelectDateToDayView = onSelectDateToDayView;
            this.onSelectMonthView = onSelectMonthView;

            setBackground(BG_MAIN);
            setBorder(new EmptyBorder(16, 24, 20, 24));

            JPanel header = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 2));
            header.setOpaque(false);
            ModernButton btnPrev = new ModernButton("‹ 이전 해", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 10);
            ModernButton btnNext = new ModernButton("다음 해 ›", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 10);
            lblYearTitle = new JLabel(currentYear + "년 연간 스케줄 오버뷰", SwingConstants.CENTER);
            lblYearTitle.setFont(uiFont(Font.BOLD, 22));
            lblYearTitle.setForeground(TEXT_PRIMARY);

            btnPrev.addActionListener(e -> { currentYear--; rebuildYearGrid(); });
            btnNext.addActionListener(e -> { currentYear++; rebuildYearGrid(); });

            header.add(btnPrev);
            header.add(lblYearTitle);
            header.add(btnNext);
            add(header, BorderLayout.NORTH);

            monthsGrid = new JPanel(new GridLayout(3, 4, 14, 14));
            monthsGrid.setOpaque(false);
            add(monthsGrid, BorderLayout.CENTER);

            rebuildYearGrid();
        }

        public void setYear(int year) {
            this.currentYear = year;
            rebuildYearGrid();
        }

        public void rebuildYearGrid() {
            lblYearTitle.setText(currentYear + "년 연간 스케줄 한눈에 보기");
            monthsGrid.removeAll();

            List<ScheduleDTO> all = controller.getRepository().findAll();
            Map<LocalDate, Integer> countByDate = new HashMap<>();
            for (ScheduleDTO s : all) {
                LocalDate d = s.startDateTime.toLocalDate();
                if (d.getYear() == currentYear) {
                    countByDate.put(d, countByDate.getOrDefault(d, 0) + 1);
                }
            }

            for (int m = 1; m <= 12; m++) {
                final int monthVal = m;
                final YearMonth ym = YearMonth.of(currentYear, monthVal);
                RoundedCardPanel card = new RoundedCardPanel(14, Color.WHITE, BORDER_COLOR);
                card.setLayout(new BorderLayout(0, 6));
                card.setBorder(new EmptyBorder(10, 12, 10, 12));

                JPanel topRow = new JPanel(new BorderLayout());
                topRow.setOpaque(false);
                JLabel lblM = new JLabel(m + "월");
                lblM.setFont(uiFont(Font.BOLD, 15));
                lblM.setForeground(TEXT_PRIMARY);

                int monthTotal = countByDate.entrySet().stream()
                        .filter(e -> e.getKey().getMonthValue() == monthVal)
                        .mapToInt(Map.Entry::getValue).sum();
                JLabel lblCnt = new JLabel(monthTotal > 0 ? ("일정 " + monthTotal + "건 ›") : "일정 없음");
                lblCnt.setFont(uiFont(Font.BOLD, 11));
                lblCnt.setForeground(monthTotal > 0 ? PRIMARY_BLUE : TEXT_MUTED);
                lblCnt.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                lblCnt.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        if (onSelectMonthView != null) onSelectMonthView.accept(ym);
                    }
                });

                topRow.add(lblM, BorderLayout.WEST);
                topRow.add(lblCnt, BorderLayout.EAST);
                card.add(topRow, BorderLayout.NORTH);

                JPanel miniGrid = new JPanel(new GridLayout(7, 7, 2, 2));
                miniGrid.setOpaque(false);
                String[] dows = {"일", "월", "화", "수", "목", "금", "토"};
                for (int i = 0; i < 7; i++) {
                    JLabel dLbl = new JLabel(dows[i], SwingConstants.CENTER);
                    dLbl.setFont(uiFont(Font.BOLD, 9));
                    dLbl.setForeground(i == 0 ? SUNDAY_RED : (i == 6 ? SATURDAY_BLUE : TEXT_MUTED));
                    miniGrid.add(dLbl);
                }

                LocalDate first = ym.atDay(1);
                int offset = first.getDayOfWeek().getValue() % 7;
                int length = ym.lengthOfMonth();
                for (int cellIdx = 0; cellIdx < 42; cellIdx++) {
                    int dayNum = cellIdx - offset + 1;
                    if (dayNum < 1 || dayNum > length) {
                        miniGrid.add(new JLabel(""));
                    } else {
                        final LocalDate d = ym.atDay(dayNum);
                        final int cnt = countByDate.getOrDefault(d, 0);
                        JLabel dayBtn = new JLabel(String.valueOf(dayNum), SwingConstants.CENTER) {
                            @Override
                            protected void paintComponent(Graphics g) {
                                if (cnt > 0) {
                                    Graphics2D g2 = (Graphics2D) g.create();
                                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                                    g2.setColor(cnt >= 2 ? PRIMARY_BLUE : PRIMARY_LIGHT_BG);
                                    int r = Math.min(getWidth(), getHeight()) - 2;
                                    g2.fillOval((getWidth() - r) / 2, (getHeight() - r) / 2, r, r);
                                    g2.dispose();
                                }
                                super.paintComponent(g);
                            }
                        };
                        dayBtn.setFont(uiFont(cnt > 0 ? Font.BOLD : Font.PLAIN, 10));
                        dayBtn.setForeground(cnt >= 2 ? Color.WHITE : (cnt == 1 ? PRIMARY_BLUE : TEXT_PRIMARY));
                        dayBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                        if (cnt > 0) {
                            dayBtn.setToolTipText(d + " : 일정 " + cnt + "건 (클릭 시 이동)");
                        }
                        dayBtn.addMouseListener(new MouseAdapter() {
                            @Override
                            public void mouseClicked(MouseEvent e) {
                                if (onSelectDateToDayView != null) onSelectDateToDayView.accept(d);
                            }
                        });
                        miniGrid.add(dayBtn);
                    }
                }

                card.add(miniGrid, BorderLayout.CENTER);
                monthsGrid.add(card);
            }
            monthsGrid.revalidate();
            monthsGrid.repaint();
        }
    }

    /** 일정 등록/수정 다이얼로그. 자연어 빠른 입력, 임시 저장 복원, 알림 설정, 시간 중복 확인을 포함한다. */
    public static class ScheduleFormDialog extends JDialog {
        private final ScheduleController controller;
        private final ScheduleDTO editingSchedule;
        private final boolean isEditMode;

        private JTextArea promptArea;
        private ModernButton btnParse;
        private JLabel lblParseStatus;
        private JPanel draftRestoredBanner;

        private JTextField titleField;
        private JLabel lblTitleError;
        private JSpinner spinStartDate;
        private JSpinner spnStartTime;
        private JSpinner spinEndDate;
        private JSpinner spinEndTime;
        private JTextField locationField;
        private JTextArea descriptionArea;
        private JCheckBox chkEnableNoti;
        private JComboBox<String> cmbNotiTime;
        private JComboBox<String> cmbRepeatTime;
        private JLabel lblDraftStatus;
        private ModernButton btnCancel;
        private ModernButton btnSubmit;

        private boolean suppressDraftCaching = false;
        private boolean committedOrExplicitlyCleared = false;

        private static final String[] NOTI_TIME_LABELS = {
            "정각 (0분 전)", "5분 전", "10분 전", "15분 전", "30분 전", "1시간 전", "1일 전"
        };
        private static final int[] NOTI_TIME_MINS = {0, 5, 10, 15, 30, 60, 1440};

        private static final String[] REPEAT_LABELS = {
            "반복 없음", "5분마다 반복", "10분마다 반복", "30분마다 반복", "1시간마다 반복", "1일마다 반복"
        };
        private static final int[] REPEAT_MINS = {0, 5, 10, 30, 60, 1440};

        public ScheduleFormDialog(Frame owner, ScheduleController controller,
                                  ScheduleDTO existingToEdit, ParsedScheduleDTO preParsed,
                                  LocalDate defaultDate) {
            super(owner, existingToEdit != null ? "일정 수정" : "일정 등록", true);
            this.controller = controller;
            this.isEditMode = (existingToEdit != null);
            this.editingSchedule = existingToEdit != null ? existingToEdit.copy() : new ScheduleDTO();

            setSize(580, 710);
            setMinimumSize(new Dimension(540, 660));
            setLocationRelativeTo(owner);
            setLayout(new BorderLayout());
            getContentPane().setBackground(Color.WHITE);

            buildUI(defaultDate);

            suppressDraftCaching = true;
            if (isEditMode) {
                populateFromScheduleDTO(editingSchedule);
            } else if (preParsed != null) {
                populateFromParsedDTO(preParsed);
            } else if (controller.getDraftManager().hasDraft()) {
                ScheduleDTO draft = controller.getDraftManager().getDraft();
                populateFromScheduleDTO(draft);
                draftRestoredBanner.setVisible(true);
                lblDraftStatus.setText("● 이전 임시 저장 데이터 복원됨");
            }
            suppressDraftCaching = false;

            addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    if (!isEditMode && !committedOrExplicitlyCleared) {
                        cacheCurrentFormAsDraft();
                    }
                }
            });
        }

        private void buildUI(LocalDate defaultDate) {
            JPanel mainContent = new JPanel();
            mainContent.setLayout(new BoxLayout(mainContent, BoxLayout.Y_AXIS));
            mainContent.setBackground(Color.WHITE);
            mainContent.setBorder(new EmptyBorder(18, 24, 16, 24));

            draftRestoredBanner = new RoundedCardPanel(10, WARNING_LIGHT, new Color(0xFC, 0xD3, 0x4D));
            draftRestoredBanner.setLayout(new BorderLayout(8, 0));
            draftRestoredBanner.setBorder(new EmptyBorder(8, 12, 8, 12));
            draftRestoredBanner.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
            JLabel lblBanner = new JLabel("💡 작성 중이던 임시 저장 데이터를 자동으로 복구했습니다.");
            lblBanner.setFont(uiFont(Font.BOLD, 12));
            lblBanner.setForeground(new Color(0x92, 0x40, 0x0E));
            ModernButton btnClearDraft = new ModernButton("비우기 (초기화)", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 8);
            btnClearDraft.setFont(uiFont(Font.BOLD, 11));
            btnClearDraft.setPreferredSize(new Dimension(106, 24));
            btnClearDraft.addActionListener(e -> {
                suppressDraftCaching = true;
                controller.getDraftManager().clearDraft();
                resetFormToBlank(defaultDate);
                draftRestoredBanner.setVisible(false);
                lblDraftStatus.setText("임시 저장 캐시 초기화됨");
                suppressDraftCaching = false;
            });
            draftRestoredBanner.add(lblBanner, BorderLayout.WEST);
            draftRestoredBanner.add(btnClearDraft, BorderLayout.EAST);
            draftRestoredBanner.setVisible(false);
            mainContent.add(draftRestoredBanner);
            mainContent.add(Box.createVerticalStrut(8));

            RoundedCardPanel aiSection = new RoundedCardPanel(14, Color.WHITE, BORDER_COLOR);
            aiSection.setLayout(new BorderLayout(0, 10));
            aiSection.setBorder(BorderFactory.createCompoundBorder(
                    new TitledBorder(new LineBorder(BORDER_COLOR, 1, true), " AI 자연어 빠른 등록 ",
                            TitledBorder.LEFT, TitledBorder.TOP, uiFont(Font.BOLD, 13), TEXT_PRIMARY),
                    new EmptyBorder(8, 12, 12, 12)
            ));
            aiSection.setMaximumSize(new Dimension(Integer.MAX_VALUE, 175));

            promptArea = new JTextArea(3, 30);
            promptArea.setLineWrap(true);
            promptArea.setWrapStyleWord(true);
            promptArea.setFont(uiFont(Font.PLAIN, 13));
            promptArea.setForeground(TEXT_PRIMARY);
            promptArea.setText("내일 오후 3시 소프트웨어공학 연구실에서 캡스톤 프로젝트 최종 회의");
            promptArea.setBorder(new EmptyBorder(8, 10, 8, 10));

            JScrollPane promptScroll = new JScrollPane(promptArea);
            promptScroll.setBorder(new LineBorder(BORDER_COLOR, 1, true));
            promptScroll.setPreferredSize(new Dimension(480, 68));

            JPanel aiBottomBar = new JPanel(new BorderLayout(0, 4));
            aiBottomBar.setOpaque(false);
            btnParse = new ModernButton("⚡ AI 자동 분석 및 필드 완성",
                    PRIMARY_LIGHT_BG, new Color(0xE0, 0xE7, 0xFF), INDIGO_PURPLE, PRIMARY_BORDER, 10);
            btnParse.setPreferredSize(new Dimension(480, 38));
            btnParse.setFont(uiFont(Font.BOLD, 13));
            btnParse.addActionListener(e -> runAsyncAIParsing());

            lblParseStatus = new JLabel("자연어 문장을 입력하고 버튼을 누르면 아래 폼 필드가 자동으로 채워집니다.");
            lblParseStatus.setFont(uiFont(Font.PLAIN, 11));
            lblParseStatus.setForeground(TEXT_MUTED);

            aiBottomBar.add(btnParse, BorderLayout.CENTER);
            aiBottomBar.add(lblParseStatus, BorderLayout.SOUTH);

            aiSection.add(promptScroll, BorderLayout.CENTER);
            aiSection.add(aiBottomBar, BorderLayout.SOUTH);
            mainContent.add(aiSection);
            mainContent.add(Box.createVerticalStrut(16));

            JPanel formGrid = new JPanel(new GridBagLayout());
            formGrid.setOpaque(false);
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(6, 4, 6, 4);
            gbc.fill = GridBagConstraints.HORIZONTAL;

            gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.22;
            formGrid.add(createFieldLabel("일정 제목 *"), gbc);

            JPanel titleWrap = new JPanel(new BorderLayout(0, 2));
            titleWrap.setOpaque(false);
            titleField = createStyledTextField("");
            lblTitleError = new JLabel("필수 입력 항목입니다: 일정 제목을 입력해 주세요.");
            lblTitleError.setFont(uiFont(Font.BOLD, 11));
            lblTitleError.setForeground(DANGER_RED);
            lblTitleError.setVisible(false);
            titleWrap.add(titleField, BorderLayout.CENTER);
            titleWrap.add(lblTitleError, BorderLayout.SOUTH);

            gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 0.78;
            formGrid.add(titleWrap, gbc);

            gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.22;
            formGrid.add(createFieldLabel("시작 일시 *"), gbc);

            Date initStart = toDate(LocalDateTime.of(defaultDate, LocalTime.of(15, 0)));
            spinStartDate = createDateSpinner(initStart, "yyyy. MM. dd.");
            spnStartTime = createDateSpinner(initStart, "HH:mm");
            JPanel startRow = new JPanel(new GridLayout(1, 2, 10, 0));
            startRow.setOpaque(false);
            startRow.add(spinStartDate);
            startRow.add(spnStartTime);

            gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 0.78;
            formGrid.add(startRow, gbc);

            gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.22;
            formGrid.add(createFieldLabel("종료 일시 *"), gbc);

            Date initEnd = toDate(LocalDateTime.of(defaultDate, LocalTime.of(16, 0)));
            spinEndDate = createDateSpinner(initEnd, "yyyy. MM. dd.");
            spinEndTime = createDateSpinner(initEnd, "HH:mm");
            JPanel endRow = new JPanel(new GridLayout(1, 2, 10, 0));
            endRow.setOpaque(false);
            endRow.add(spinEndDate);
            endRow.add(spinEndTime);

            gbc.gridx = 1; gbc.gridy = 2; gbc.weightx = 0.78;
            formGrid.add(endRow, gbc);

            gbc.gridx = 0; gbc.gridy = 3; gbc.weightx = 0.22;
            formGrid.add(createFieldLabel("장소"), gbc);

            locationField = createStyledTextField("");
            gbc.gridx = 1; gbc.gridy = 3; gbc.weightx = 0.78;
            formGrid.add(locationField, gbc);

            gbc.gridx = 0; gbc.gridy = 4; gbc.weightx = 0.22;
            gbc.anchor = GridBagConstraints.NORTHWEST;
            formGrid.add(createFieldLabel("상세 내용"), gbc);

            descriptionArea = new JTextArea(3, 25);
            descriptionArea.setLineWrap(true);
            descriptionArea.setWrapStyleWord(true);
            descriptionArea.setFont(uiFont(Font.PLAIN, 13));
            descriptionArea.setBorder(new EmptyBorder(8, 10, 8, 10));
            JScrollPane descScroll = new JScrollPane(descriptionArea);
            descScroll.setBorder(new LineBorder(BORDER_COLOR, 1, true));
            descScroll.setPreferredSize(new Dimension(360, 74));

            gbc.gridx = 1; gbc.gridy = 4; gbc.weightx = 0.78;
            formGrid.add(descScroll, gbc);

            mainContent.add(formGrid);
            mainContent.add(Box.createVerticalStrut(12));

            JSeparator sep = new JSeparator();
            sep.setForeground(BORDER_COLOR);
            sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 2));
            mainContent.add(sep);
            mainContent.add(Box.createVerticalStrut(10));

            JPanel notiPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 2));
            notiPanel.setOpaque(false);
            notiPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

            chkEnableNoti = new JCheckBox("알림 설정", true);
            chkEnableNoti.setOpaque(false);
            chkEnableNoti.setFont(uiFont(Font.BOLD, 13));
            chkEnableNoti.setForeground(TEXT_PRIMARY);

            cmbNotiTime = new JComboBox<>(NOTI_TIME_LABELS);
            cmbNotiTime.setSelectedIndex(4);
            cmbNotiTime.setFont(uiFont(Font.PLAIN, 13));
            cmbNotiTime.setPreferredSize(new Dimension(135, 34));

            cmbRepeatTime = new JComboBox<>(REPEAT_LABELS);
            cmbRepeatTime.setSelectedIndex(0);
            cmbRepeatTime.setFont(uiFont(Font.PLAIN, 13));
            cmbRepeatTime.setPreferredSize(new Dimension(135, 34));

            chkEnableNoti.addActionListener(e -> {
                boolean en = chkEnableNoti.isSelected();
                cmbNotiTime.setEnabled(en);
                cmbRepeatTime.setEnabled(en);
                cacheCurrentFormAsDraft();
            });

            notiPanel.add(chkEnableNoti);
            notiPanel.add(cmbNotiTime);
            notiPanel.add(cmbRepeatTime);
            mainContent.add(notiPanel);

            add(mainContent, BorderLayout.CENTER);

            JPanel footer = new JPanel(new BorderLayout());
            footer.setBackground(new Color(0xF8, 0xFA, 0xFC));
            footer.setBorder(BorderFactory.createCompoundBorder(
                    new MatteBorder(1, 0, 0, 0, BORDER_COLOR),
                    new EmptyBorder(12, 24, 12, 24)
            ));

            lblDraftStatus = new JLabel(isEditMode ? "기존 일정을 수정합니다." : "● 입력 내용 자동 임시 저장 활성");
            lblDraftStatus.setFont(uiFont(Font.PLAIN, 12));
            lblDraftStatus.setForeground(TEXT_MUTED);
            footer.add(lblDraftStatus, BorderLayout.WEST);

            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
            btnRow.setOpaque(false);

            if (isEditMode) {
                ModernButton btnDelete = new ModernButton("삭제", DANGER_LIGHT, new Color(0xFE, 0xCA, 0xCA), DANGER_RED, new Color(0xFC, 0xA5, 0xA5), 8);
                btnDelete.setPreferredSize(new Dimension(80, 38));
                btnDelete.addActionListener(e -> handleDelete());
                btnRow.add(btnDelete);
            }

            btnCancel = new ModernButton("취소", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 8);
            btnCancel.setPreferredSize(new Dimension(92, 38));
            btnCancel.addActionListener(e -> {
                if (!isEditMode && !committedOrExplicitlyCleared) {
                    cacheCurrentFormAsDraft();
                }
                dispose();
            });

            btnSubmit = new ModernButton("저장", DARK_NAVY_BTN, new Color(0x1E, 0x22, 0x29), Color.WHITE, null, 8);
            btnSubmit.setPreferredSize(new Dimension(98, 38));
            btnSubmit.addActionListener(e -> handleCommitSave());

            btnRow.add(btnCancel);
            btnRow.add(btnSubmit);
            footer.add(btnRow, BorderLayout.EAST);

            add(footer, BorderLayout.SOUTH);

            DocumentListener docListener = new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { onFieldEdited(); }
                @Override public void removeUpdate(DocumentEvent e) { onFieldEdited(); }
                @Override public void changedUpdate(DocumentEvent e) { onFieldEdited(); }
            };
            titleField.getDocument().addDocumentListener(docListener);
            locationField.getDocument().addDocumentListener(docListener);
            descriptionArea.getDocument().addDocumentListener(docListener);
        }

        private void onFieldEdited() {
            if (titleField.getText() != null && !titleField.getText().trim().isEmpty()) {
                lblTitleError.setVisible(false);
                titleField.setBorder(BorderFactory.createCompoundBorder(
                        new LineBorder(BORDER_COLOR, 1, true),
                        new EmptyBorder(7, 10, 7, 10)
                ));
            }
            if (!isEditMode && !suppressDraftCaching) {
                cacheCurrentFormAsDraft();
            }
        }

        private void cacheCurrentFormAsDraft() {
            ScheduleDTO dto = buildScheduleDTOFromForm();
            controller.saveOrUpdateSchedule(dto, true);
            if (controller.getDraftManager().hasDraft()) {
                lblDraftStatus.setText("● 임시 저장됨 (" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + ")");
                lblDraftStatus.setForeground(PRIMARY_BLUE);
            }
        }

        private void runAsyncAIParsing() {
            final String raw = promptArea.getText();
            if (raw == null || raw.trim().isEmpty()) {
                lblParseStatus.setText("⚠ 분석할 자연어 문장을 먼저 입력해 주세요.");
                lblParseStatus.setForeground(DANGER_RED);
                return;
            }
            btnParse.setEnabled(false);
            btnParse.setText("⏳ AI가 일정 문장을 분석 중입니다...");

            SwingWorker<ParsedScheduleDTO, Void> worker = new SwingWorker<>() {
                @Override
                protected ParsedScheduleDTO doInBackground() {
                    return controller.parseNaturalLanguagePrompt(raw);
                }

                @Override
                protected void done() {
                    btnParse.setEnabled(true);
                    btnParse.setText("⚡ AI 자동 분석 및 필드 완성");
                    try {
                        ParsedScheduleDTO parsed = get();
                        populateFromParsedDTO(parsed);
                        lblParseStatus.setText("✓ " + parsed.parseConfidenceNote + " — 내용을 확인 후 [저장]을 누르세요.");
                        lblParseStatus.setForeground(SUCCESS_GREEN);
                        cacheCurrentFormAsDraft();
                    } catch (Exception ex) {
                        lblParseStatus.setText("⚠ 분석 중 오류가 발생했습니다. 수동으로 입력해 주세요.");
                        lblParseStatus.setForeground(DANGER_RED);
                    }
                }
            };
            worker.execute();
        }

        /** @param parsed 자연어 분석 결과. 폼의 각 필드를 채운다. */
        public void populateFromParsedDTO(ParsedScheduleDTO parsed) {
            if (parsed == null) return;
            if (parsed.rawPrompt != null && !parsed.rawPrompt.isEmpty()) {
                promptArea.setText(parsed.rawPrompt);
            }
            if (parsed.title != null) titleField.setText(parsed.title);
            if (parsed.location != null) locationField.setText(parsed.location);
            if (parsed.description != null) descriptionArea.setText(parsed.description);
            if (parsed.startDateTime != null) {
                Date sd = toDate(parsed.startDateTime);
                spinStartDate.setValue(sd);
                spnStartTime.setValue(sd);
            }
            if (parsed.endDateTime != null) {
                Date ed = toDate(parsed.endDateTime);
                spinEndDate.setValue(ed);
                spinEndTime.setValue(ed);
            }
        }

        private void populateFromScheduleDTO(ScheduleDTO dto) {
            if (dto == null) return;
            titleField.setText(dto.title != null ? dto.title : "");
            locationField.setText(dto.location != null ? dto.location : "");
            descriptionArea.setText(dto.description != null ? dto.description : "");
            if (dto.startDateTime != null) {
                Date sd = toDate(dto.startDateTime);
                spinStartDate.setValue(sd);
                spnStartTime.setValue(sd);
            }
            if (dto.endDateTime != null) {
                Date ed = toDate(dto.endDateTime);
                spinEndDate.setValue(ed);
                spinEndTime.setValue(ed);
            }
            chkEnableNoti.setSelected(dto.notificationEnabled);
            cmbNotiTime.setEnabled(dto.notificationEnabled);
            cmbRepeatTime.setEnabled(dto.notificationEnabled);

            for (int i = 0; i < NOTI_TIME_MINS.length; i++) {
                if (NOTI_TIME_MINS[i] == dto.notificationLeadMinutes) {
                    cmbNotiTime.setSelectedIndex(i);
                    break;
                }
            }
            for (int i = 0; i < REPEAT_MINS.length; i++) {
                if (REPEAT_MINS[i] == dto.repeatIntervalMinutes) {
                    cmbRepeatTime.setSelectedIndex(i);
                    break;
                }
            }
        }

        private void resetFormToBlank(LocalDate defaultDate) {
            titleField.setText("");
            locationField.setText("");
            descriptionArea.setText("");
            Date s = toDate(LocalDateTime.of(defaultDate, LocalTime.of(15, 0)));
            Date e = toDate(LocalDateTime.of(defaultDate, LocalTime.of(16, 0)));
            spinStartDate.setValue(s);
            spnStartTime.setValue(s);
            spinEndDate.setValue(e);
            spinEndTime.setValue(e);
            chkEnableNoti.setSelected(true);
            cmbNotiTime.setSelectedIndex(4);
            cmbRepeatTime.setSelectedIndex(0);
        }

        private ScheduleDTO buildScheduleDTOFromForm() {
            LocalDate sDate = toLocalDate((Date) spinStartDate.getValue());
            LocalTime sTime = toLocalTime((Date) spnStartTime.getValue());
            LocalDate eDate = toLocalDate((Date) spinEndDate.getValue());
            LocalTime eTime = toLocalTime((Date) spinEndTime.getValue());

            int notiMin = NOTI_TIME_MINS[Math.max(0, cmbNotiTime.getSelectedIndex())];
            int repMin = REPEAT_MINS[Math.max(0, cmbRepeatTime.getSelectedIndex())];

            return new ScheduleDTO(
                    editingSchedule.id,
                    titleField.getText().trim(),
                    LocalDateTime.of(sDate, sTime),
                    LocalDateTime.of(eDate, eTime),
                    locationField.getText().trim(),
                    descriptionArea.getText().trim(),
                    chkEnableNoti.isSelected(),
                    notiMin,
                    repMin,
                    editingSchedule.colorIndex
            );
        }

        private void handleCommitSave() {
            ScheduleDTO dto = buildScheduleDTOFromForm();

            if (dto.title.isEmpty()) {
                lblTitleError.setVisible(true);
                titleField.setBorder(BorderFactory.createCompoundBorder(
                        new LineBorder(DANGER_RED, 2, true),
                        new EmptyBorder(6, 9, 6, 9)
                ));
                titleField.requestFocusInWindow();
                return;
            }

            if (!dto.endDateTime.isAfter(dto.startDateTime)) {
                JOptionPane.showMessageDialog(this,
                        "종료 일시는 시작 일시보다 이후여야 합니다.\n시작 및 종료 시간을 다시 확인해 주세요.",
                        "유효하지 않은 시간 설정", JOptionPane.WARNING_MESSAGE);
                return;
            }

            List<ScheduleDTO> overlaps = controller.getRepository().findOverlapping(
                    dto.startDateTime, dto.endDateTime, isEditMode ? dto.id : null);
            if (!overlaps.isEmpty()) {
                ScheduleDTO firstConflict = overlaps.get(0);
                String[] options = {"시간 조정하기", "그대로 중복 등록"};
                int choice = JOptionPane.showOptionDialog(this,
                        String.format("해당 시간대에 이미 등록된 일정이 있습니다:\n• [%s] (%s)\n\n시간을 다시 조정하시겠습니까, 아니면 중복 등록하시겠습니까?",
                                firstConflict.title, firstConflict.getTimeRangeText()),
                        "일정 시간 중복 감지",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.QUESTION_MESSAGE,
                        null, options, options[0]);
                if (choice == 0 || choice == JOptionPane.CLOSED_OPTION) {
                    return;
                }
            }

            boolean ok = controller.saveOrUpdateSchedule(dto, false);
            if (ok) {
                committedOrExplicitlyCleared = true;
                dispose();
            }
        }

        private void handleDelete() {
            int confirm = JOptionPane.showConfirmDialog(this,
                    String.format("'%s' 일정을 정말 삭제하시겠습니까?\n삭제된 일정과 알림 대기열은 복구할 수 없습니다.", editingSchedule.title),
                    "일정 삭제 확인", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                controller.getRepository().deleteById(editingSchedule.id);
                committedOrExplicitlyCleared = true;
                if (controller.mainFrame != null) {
                    controller.mainFrame.refreshAllViews();
                }
                dispose();
            }
        }

        private JLabel createFieldLabel(String text) {
            JLabel lbl = new JLabel(text);
            lbl.setFont(uiFont(Font.BOLD, 13));
            lbl.setForeground(TEXT_PRIMARY);
            return lbl;
        }

        private JTextField createStyledTextField(String text) {
            JTextField tf = new JTextField(text);
            tf.setFont(uiFont(Font.PLAIN, 13));
            tf.setForeground(TEXT_PRIMARY);
            tf.setBorder(BorderFactory.createCompoundBorder(
                    new LineBorder(BORDER_COLOR, 1, true),
                    new EmptyBorder(7, 10, 7, 10)
            ));
            return tf;
        }

        private JSpinner createDateSpinner(Date initialDate, String formatPattern) {
            SpinnerDateModel model = new SpinnerDateModel(initialDate, null, null, Calendar.MINUTE);
            JSpinner spinner = new JSpinner(model);
            JSpinner.DateEditor editor = new JSpinner.DateEditor(spinner, formatPattern);
            editor.getTextField().setFont(uiFont(Font.PLAIN, 13));
            editor.getTextField().setBorder(new EmptyBorder(6, 8, 6, 8));
            spinner.setEditor(editor);
            spinner.setBorder(new LineBorder(BORDER_COLOR, 1, true));
            return spinner;
        }

        private static Date toDate(LocalDateTime ldt) {
            return Date.from(ldt.atZone(ZoneId.systemDefault()).toInstant());
        }

        private static LocalDate toLocalDate(Date d) {
            return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }

        private static LocalTime toLocalTime(Date d) {
            LocalTime t = d.toInstant().atZone(ZoneId.systemDefault()).toLocalTime();
            return LocalTime.of(t.getHour(), t.getMinute());
        }
    }

    /** 자연어 문장만 입력해 일정을 빠르게 만드는 다이얼로그. */
    /** Gemini API 키와 모델을 앱 안에서 등록, 확인, 삭제하는 설정 창. */
    public static class GeminiKeySettingsDialog extends JDialog {
        private final JPasswordField keyField = new JPasswordField();
        private final JTextField modelField = new JTextField();
        private final JLabel lblStatus = new JLabel(" ");
        private final JLabel lblCurrent = new JLabel();
        private boolean saved = false;

        public GeminiKeySettingsDialog(Window owner) {
            super(owner, "Gemini API 키 설정", ModalityType.APPLICATION_MODAL);
            setSize(540, 430);
            setLocationRelativeTo(owner);
            setLayout(new BorderLayout());
            getContentPane().setBackground(Color.WHITE);

            JPanel body = new JPanel();
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            body.setBackground(Color.WHITE);
            body.setBorder(new EmptyBorder(20, 24, 12, 24));

            JLabel title = new JLabel("Gemini API 키 설정");
            title.setFont(uiFont(Font.BOLD, 17));
            title.setForeground(TEXT_PRIMARY);
            body.add(leftAligned(title));
            body.add(Box.createVerticalStrut(6));

            JLabel sub = new JLabel("<html>AI 자연어 일정 등록에 쓸 키를 입력하세요. 키는 이 PC의 사용자 홈 폴더에만 저장되며,<br/>"
                    + "키가 없으면 내장 한국어 파서로 분석합니다.</html>");
            sub.setFont(uiFont(Font.PLAIN, 12));
            sub.setForeground(TEXT_SECONDARY);
            body.add(leftAligned(sub));
            body.add(Box.createVerticalStrut(6));

            JLabel lblLink = new JLabel("<html><u>Google AI Studio에서 Gemini API 키 발급받기 ↗</u></html>");
            lblLink.setFont(uiFont(Font.BOLD, 12));
            lblLink.setForeground(PRIMARY_BLUE);
            lblLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            lblLink.setToolTipText(AIPromptParser.API_KEY_PAGE);
            lblLink.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    openApiKeyPage();
                }
            });
            body.add(leftAligned(lblLink));
            body.add(Box.createVerticalStrut(10));

            lblCurrent.setFont(uiFont(Font.BOLD, 12));
            body.add(leftAligned(lblCurrent));
            body.add(Box.createVerticalStrut(14));

            JLabel lblKey = new JLabel("API 키");
            lblKey.setFont(uiFont(Font.BOLD, 12));
            lblKey.setForeground(TEXT_PRIMARY);
            body.add(leftAligned(lblKey));
            body.add(Box.createVerticalStrut(4));

            JPanel keyRow = new JPanel(new BorderLayout(8, 0));
            keyRow.setOpaque(false);
            keyField.setFont(uiFont(Font.PLAIN, 13));
            keyField.setBorder(new CompoundBorder(new LineBorder(PRIMARY_BORDER, 1, true), new EmptyBorder(6, 8, 6, 8)));
            char echo = keyField.getEchoChar();
            JCheckBox chkShow = new JCheckBox("보기");
            chkShow.setFont(uiFont(Font.PLAIN, 12));
            chkShow.setOpaque(false);
            chkShow.addActionListener(e -> keyField.setEchoChar(chkShow.isSelected() ? (char) 0 : echo));
            keyRow.add(keyField, BorderLayout.CENTER);
            keyRow.add(chkShow, BorderLayout.EAST);
            body.add(leftAligned(keyRow));
            body.add(Box.createVerticalStrut(12));

            JLabel lblModel = new JLabel("모델 (비우면 기본값 " + AIPromptParser.DEFAULT_MODEL + ")");
            lblModel.setFont(uiFont(Font.BOLD, 12));
            lblModel.setForeground(TEXT_PRIMARY);
            body.add(leftAligned(lblModel));
            body.add(Box.createVerticalStrut(4));
            modelField.setFont(uiFont(Font.PLAIN, 13));
            modelField.setBorder(new CompoundBorder(new LineBorder(BORDER_COLOR, 1, true), new EmptyBorder(6, 8, 6, 8)));
            String savedModel = AIPromptParser.getSavedModel();
            modelField.setText(savedModel == null ? "" : savedModel);
            body.add(leftAligned(modelField));
            body.add(Box.createVerticalStrut(12));

            lblStatus.setFont(uiFont(Font.PLAIN, 12));
            body.add(leftAligned(lblStatus));
            add(body, BorderLayout.CENTER);

            JPanel footer = new JPanel(new BorderLayout());
            footer.setBackground(BG_MAIN);
            footer.setBorder(new CompoundBorder(new MatteBorder(1, 0, 0, 0, BORDER_COLOR), new EmptyBorder(10, 14, 10, 14)));

            ModernButton btnDelete = new ModernButton("저장된 키 삭제", Color.WHITE, BG_SUBTLE, DANGER_RED, BORDER_COLOR, 8);
            btnDelete.setPreferredSize(new Dimension(120, 36));
            btnDelete.addActionListener(e -> onDelete());

            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            right.setOpaque(false);
            ModernButton btnTest = new ModernButton("연결 테스트", Color.WHITE, BG_SUBTLE, PRIMARY_BLUE, PRIMARY_BORDER, 8);
            btnTest.setPreferredSize(new Dimension(100, 36));
            btnTest.addActionListener(e -> onTest(btnTest));
            ModernButton btnCancel = new ModernButton("닫기", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 8);
            btnCancel.setPreferredSize(new Dimension(72, 36));
            btnCancel.addActionListener(e -> dispose());
            ModernButton btnSave = new ModernButton("저장", PRIMARY_BLUE, PRIMARY_BLUE_HOVER, Color.WHITE, null, 8);
            btnSave.setPreferredSize(new Dimension(72, 36));
            btnSave.addActionListener(e -> onSave());
            right.add(btnTest);
            right.add(btnCancel);
            right.add(btnSave);

            footer.add(btnDelete, BorderLayout.WEST);
            footer.add(right, BorderLayout.EAST);
            add(footer, BorderLayout.SOUTH);

            getRootPane().setDefaultButton(null);
            refreshCurrentStatus();
        }

        /** 기본 브라우저로 키 발급 페이지를 연다. 열 수 없으면 주소를 클립보드에 복사한다. */
        private void openApiKeyPage() {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(new java.net.URI(AIPromptParser.API_KEY_PAGE));
                    setStatus("브라우저에서 키 발급 페이지를 열었습니다. 발급받은 키를 위 칸에 붙여 넣으세요.", TEXT_SECONDARY);
                    return;
                }
            } catch (Exception ignored) {
                // 아래에서 주소 복사로 대신한다.
            }
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(AIPromptParser.API_KEY_PAGE), null);
            setStatus("브라우저를 열 수 없어 주소를 복사했습니다: " + AIPromptParser.API_KEY_PAGE, WARNING_AMBER);
        }

        private static JComponent leftAligned(JComponent c) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            if (c instanceof JTextField || c instanceof JPanel) {
                c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + 4));
            }
            return c;
        }

        private void refreshCurrentStatus() {
            String source = AIPromptParser.describeKeySource();
            if (source == null) {
                lblCurrent.setText("현재 상태: 키 없음 — 내장 파서로 분석합니다.");
                lblCurrent.setForeground(TEXT_MUTED);
            } else {
                lblCurrent.setText("현재 상태: " + source + "의 키 사용 중 ("
                        + AIPromptParser.maskKey(AIPromptParser.resolveApiKey()) + ", 모델 " + AIPromptParser.resolveModel() + ")");
                lblCurrent.setForeground(SUCCESS_GREEN);
            }
        }

        private void setStatus(String text, Color color) {
            lblStatus.setText(text);
            lblStatus.setForeground(color);
        }

        private void onSave() {
            String key = new String(keyField.getPassword()).trim();
            try {
                if (key.isEmpty()) {
                    if (AIPromptParser.getSavedApiKey() == null) {
                        setStatus("키를 입력해 주세요.", DANGER_RED);
                        return;
                    }
                    // 키는 그대로 두고 모델만 바꾼다.
                    AIPromptParser.saveSettings(AIPromptParser.getSavedApiKey(), modelField.getText());
                } else {
                    AIPromptParser.saveSettings(key, modelField.getText());
                }
                saved = true;
                keyField.setText("");
                refreshCurrentStatus();
                String source = AIPromptParser.describeKeySource();
                if ("시스템 속성".equals(source)) {
                    setStatus("저장했습니다. 단, 실행 옵션(-Dgemini.api.key)의 키가 우선 적용됩니다.", WARNING_AMBER);
                } else {
                    setStatus("저장했습니다. 다음 AI 분석부터 바로 적용됩니다.", SUCCESS_GREEN);
                }
            } catch (IOException ex) {
                setStatus("저장 실패: " + ex.getMessage(), DANGER_RED);
            }
        }

        private void onDelete() {
            if (AIPromptParser.getSavedApiKey() == null) {
                setStatus("앱에 저장된 키가 없습니다.", TEXT_MUTED);
                return;
            }
            int ok = JOptionPane.showConfirmDialog(this, "앱에 저장된 Gemini 키를 삭제할까요?", "키 삭제",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (ok != JOptionPane.YES_OPTION) return;
            try {
                AIPromptParser.clearSavedApiKey();
                saved = true;
                refreshCurrentStatus();
                String source = AIPromptParser.describeKeySource();
                setStatus(source == null ? "삭제했습니다. 이제 내장 파서로 분석합니다."
                        : "삭제했습니다. " + source + "의 키가 대신 쓰입니다.", TEXT_SECONDARY);
            } catch (IOException ex) {
                setStatus("삭제 실패: " + ex.getMessage(), DANGER_RED);
            }
        }

        private void onTest(ModernButton btnTest) {
            String typed = new String(keyField.getPassword()).trim();
            final String key = typed.isEmpty() ? AIPromptParser.resolveApiKey() : typed;
            if (key == null) {
                setStatus("테스트할 키를 입력해 주세요.", DANGER_RED);
                return;
            }
            final String model = modelField.getText().trim().isEmpty() ? AIPromptParser.resolveModel() : modelField.getText().trim();
            btnTest.setEnabled(false);
            setStatus("확인 중...", TEXT_SECONDARY);
            new SwingWorker<String, Void>() {
                @Override
                protected String doInBackground() throws Exception {
                    return AIPromptParser.testConnection(key, model);
                }

                @Override
                protected void done() {
                    btnTest.setEnabled(true);
                    try {
                        setStatus(get(), SUCCESS_GREEN);
                    } catch (Exception ex) {
                        Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                        setStatus(c.getMessage(), DANGER_RED);
                    }
                }
            }.execute();
        }

        /** @return 창을 연 동안 키 설정이 바뀌었으면 true */
        public boolean isSaved() {
            return saved;
        }
    }

    public static class PromptInputModal extends JDialog {
        public PromptInputModal(Frame owner, ScheduleController controller, LocalDate targetDate) {
            super(owner, "AI 자연어 프롬프트 일정 등록", true);
            setSize(560, 360);
            setLocationRelativeTo(owner);
            setLayout(new BorderLayout());
            getContentPane().setBackground(Color.WHITE);

            JPanel body = new JPanel(new BorderLayout(0, 12));
            body.setBackground(Color.WHITE);
            body.setBorder(new EmptyBorder(20, 24, 16, 24));

            JLabel title = new JLabel("💬 AI 자연어 한 줄 일정 등록");
            title.setFont(uiFont(Font.BOLD, 17));
            title.setForeground(TEXT_PRIMARY);

            JLabel sub = new JLabel("<html>일상적인 문장으로 일정을 입력하면 AI가 날짜·시간·장소·제목을 추출하여<br/>확인용 등록 폼에 자동으로 채워 넣습니다.</html>");
            sub.setFont(uiFont(Font.PLAIN, 12));
            sub.setForeground(TEXT_SECONDARY);

            JPanel topHead = new JPanel(new BorderLayout(0, 6));
            topHead.setOpaque(false);
            topHead.add(title, BorderLayout.NORTH);
            topHead.add(sub, BorderLayout.SOUTH);
            body.add(topHead, BorderLayout.NORTH);

            JTextArea inputArea = new JTextArea("내일 오후 3시 회의실 A에서 팀 프로젝트 최종 회의");
            inputArea.setFont(uiFont(Font.PLAIN, 14));
            inputArea.setLineWrap(true);
            inputArea.setWrapStyleWord(true);
            inputArea.setBorder(new EmptyBorder(10, 12, 10, 12));
            JScrollPane scroll = new JScrollPane(inputArea);
            scroll.setBorder(new LineBorder(PRIMARY_BORDER, 1, true));
            body.add(scroll, BorderLayout.CENTER);

            JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            chips.setOpaque(false);
            String[] examples = {
                "오늘 오후 2시 공대 7호관에서 알고리즘 세미나",
                "모레 오전 10시 반 도서관에서 캡스톤 보고서 작성",
                "10월 22일 저녁 7시 강남역에서 팀 저녁 모임"
            };
            for (String ex : examples) {
                JButton chip = new JButton("예시: " + (ex.length() > 16 ? ex.substring(0, 16) + "…" : ex));
                chip.setFont(uiFont(Font.PLAIN, 11));
                chip.setFocusPainted(false);
                chip.setBackground(BG_SUBTLE);
                chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                chip.addActionListener(e -> inputArea.setText(ex));
                chips.add(chip);
            }
            JLabel lblEngine = new JLabel();
            lblEngine.setFont(uiFont(Font.PLAIN, 11));
            Runnable refreshEngine = () -> {
                boolean hasKey = AIPromptParser.resolveApiKey() != null;
                lblEngine.setText(hasKey ? "분석 엔진: Gemini (" + AIPromptParser.resolveModel() + ")" : "분석 엔진: 내장 파서 (Gemini 키 없음)");
                lblEngine.setForeground(hasKey ? SUCCESS_GREEN : TEXT_MUTED);
            };
            refreshEngine.run();
            lblEngine.setBorder(new EmptyBorder(0, 2, 0, 0));
            JPanel southInfo = new JPanel(new BorderLayout(0, 8));
            southInfo.setOpaque(false);
            southInfo.add(chips, BorderLayout.NORTH);
            southInfo.add(lblEngine, BorderLayout.SOUTH);
            body.add(southInfo, BorderLayout.SOUTH);

            add(body, BorderLayout.CENTER);

            JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
            footer.setBackground(BG_MAIN);
            footer.setBorder(new MatteBorder(1, 0, 0, 0, BORDER_COLOR));

            ModernButton btnKey = new ModernButton("AI 키 설정", Color.WHITE, BG_SUBTLE, PRIMARY_BLUE, PRIMARY_BORDER, 8);
            btnKey.setPreferredSize(new Dimension(92, 36));
            btnKey.addActionListener(e -> {
                new GeminiKeySettingsDialog(this).setVisible(true);
                refreshEngine.run();
            });
            JPanel footerLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            footerLeft.setOpaque(false);
            footerLeft.add(btnKey);

            ModernButton btnCancel = new ModernButton("취소", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 8);
            btnCancel.setPreferredSize(new Dimension(88, 36));
            btnCancel.addActionListener(e -> dispose());

            ModernButton btnAnalyze = new ModernButton("⚡ AI 분석 및 등록 폼 열기", PRIMARY_BLUE, PRIMARY_BLUE_HOVER, Color.WHITE, null, 8);
            btnAnalyze.setPreferredSize(new Dimension(190, 36));
            btnAnalyze.addActionListener(e -> {
                String text = inputArea.getText().trim();
                if (text.isEmpty()) return;
                btnAnalyze.setEnabled(false);
                btnAnalyze.setText("분석 중...");
                SwingWorker<ParsedScheduleDTO, Void> worker = new SwingWorker<>() {
                    @Override
                    protected ParsedScheduleDTO doInBackground() {
                        return controller.parseNaturalLanguagePrompt(text);
                    }

                    @Override
                    protected void done() {
                        try {
                            ParsedScheduleDTO parsed = get();
                            dispose();
                            ScheduleFormDialog form = new ScheduleFormDialog(owner, controller, null, parsed, targetDate);
                            form.setVisible(true);
                        } catch (Exception ignored) {
                            dispose();
                        }
                    }
                };
                worker.execute();
            });

            JPanel footerRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
            footerRight.setOpaque(false);
            footerRight.add(btnCancel);
            footerRight.add(btnAnalyze);
            footer.setLayout(new BorderLayout());
            footer.setBorder(new CompoundBorder(new MatteBorder(1, 0, 0, 0, BORDER_COLOR), new EmptyBorder(10, 12, 10, 12)));
            footer.add(footerLeft, BorderLayout.WEST);
            footer.add(footerRight, BorderLayout.EAST);
            add(footer, BorderLayout.SOUTH);
        }
    }

    /** 일정 상세 정보를 보여 주고 수정이나 삭제를 할 수 있는 다이얼로그. */
    public static class ScheduleDetailDialog extends JDialog {
        public ScheduleDetailDialog(Frame owner, ScheduleController controller, ScheduleDTO scheduleIdHolder) {
            super(owner, "일정 상세 정보", true);
            Optional<ScheduleDTO> opt = controller.getRepository().findById(scheduleIdHolder.id);
            if (opt.isEmpty()) {
                JOptionPane.showMessageDialog(owner,
                        "존재하지 않거나 삭제된 일정입니다.",
                        "일정 조회 안내", JOptionPane.WARNING_MESSAGE);
                if (controller.mainFrame != null) controller.mainFrame.refreshAllViews();
                dispose();
                return;
            }
            ScheduleDTO dto = opt.get();

            setSize(460, 380);
            setLocationRelativeTo(owner);
            setLayout(new BorderLayout());
            getContentPane().setBackground(Color.WHITE);

            JPanel content = new JPanel();
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
            content.setBackground(Color.WHITE);
            content.setBorder(new EmptyBorder(22, 26, 18, 26));

            JLabel badge = new JLabel(" ● 일정 상세 메타데이터 ");
            badge.setFont(uiFont(Font.BOLD, 12));
            badge.setForeground(PRIMARY_BLUE);
            content.add(badge);
            content.add(Box.createVerticalStrut(6));

            JLabel lblTitle = new JLabel(dto.title);
            lblTitle.setFont(uiFont(Font.BOLD, 20));
            lblTitle.setForeground(TEXT_PRIMARY);
            content.add(lblTitle);
            content.add(Box.createVerticalStrut(16));

            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN);
            content.add(createDetailRow("🕒 시작 일시", dto.startDateTime.format(dtf)));
            content.add(Box.createVerticalStrut(8));
            content.add(createDetailRow("🏁 종료 일시", dto.endDateTime.format(dtf)));
            content.add(Box.createVerticalStrut(8));
            content.add(createDetailRow("📍 장소", dto.location.isEmpty() ? "지정된 장소 없음" : dto.location));
            content.add(Box.createVerticalStrut(8));
            content.add(createDetailRow("🔔 알림 규칙", dto.getNotificationSummary()));
            content.add(Box.createVerticalStrut(12));

            JLabel lblDescHead = new JLabel("📝 상세 설명");
            lblDescHead.setFont(uiFont(Font.BOLD, 12));
            lblDescHead.setForeground(TEXT_SECONDARY);
            content.add(lblDescHead);
            content.add(Box.createVerticalStrut(4));

            JTextArea descBox = new JTextArea(dto.description.isEmpty() ? "(상세 설명이 없습니다.)" : dto.description);
            descBox.setEditable(false);
            descBox.setLineWrap(true);
            descBox.setWrapStyleWord(true);
            descBox.setFont(uiFont(Font.PLAIN, 13));
            descBox.setBackground(BG_MAIN);
            descBox.setBorder(new EmptyBorder(8, 10, 8, 10));
            JScrollPane scroll = new JScrollPane(descBox);
            scroll.setBorder(new LineBorder(BORDER_COLOR, 1, true));
            scroll.setPreferredSize(new Dimension(380, 75));
            content.add(scroll);

            add(content, BorderLayout.CENTER);

            JPanel footer = new JPanel(new BorderLayout());
            footer.setBackground(BG_MAIN);
            footer.setBorder(BorderFactory.createCompoundBorder(
                    new MatteBorder(1, 0, 0, 0, BORDER_COLOR),
                    new EmptyBorder(10, 20, 10, 20)
            ));

            ModernButton btnDel = new ModernButton("삭제", DANGER_LIGHT, new Color(0xFE, 0xCA, 0xCA), DANGER_RED, new Color(0xFC, 0xA5, 0xA5), 8);
            btnDel.setPreferredSize(new Dimension(76, 36));
            btnDel.addActionListener(e -> {
                int ans = JOptionPane.showConfirmDialog(this,
                        String.format("'%s' 일정을 삭제하시겠습니까?", dto.title),
                        "등록 일정 삭제 확인", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (ans == JOptionPane.YES_OPTION) {
                    controller.getRepository().deleteById(dto.id);
                    if (controller.mainFrame != null) controller.mainFrame.refreshAllViews();
                    dispose();
                }
            });
            footer.add(btnDel, BorderLayout.WEST);

            JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            rightBtns.setOpaque(false);
            ModernButton btnClose = new ModernButton("닫기", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 8);
            btnClose.setPreferredSize(new Dimension(76, 36));
            btnClose.addActionListener(e -> dispose());

            ModernButton btnEdit = new ModernButton("수정", PRIMARY_BLUE, PRIMARY_BLUE_HOVER, Color.WHITE, null, 8);
            btnEdit.setPreferredSize(new Dimension(86, 36));
            btnEdit.addActionListener(e -> {
                dispose();
                ScheduleFormDialog editDlg = new ScheduleFormDialog(owner, controller, dto, null, dto.startDateTime.toLocalDate());
                editDlg.setVisible(true);
            });

            rightBtns.add(btnClose);
            rightBtns.add(btnEdit);
            footer.add(rightBtns, BorderLayout.EAST);

            add(footer, BorderLayout.SOUTH);
        }

        private JPanel createDetailRow(String key, String val) {
            JPanel row = new JPanel(new BorderLayout(10, 0));
            row.setOpaque(false);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
            JLabel k = new JLabel(key);
            k.setFont(uiFont(Font.BOLD, 12));
            k.setForeground(TEXT_SECONDARY);
            k.setPreferredSize(new Dimension(95, 22));
            JLabel v = new JLabel(val);
            v.setFont(uiFont(Font.PLAIN, 13));
            v.setForeground(TEXT_PRIMARY);
            row.add(k, BorderLayout.WEST);
            row.add(v, BorderLayout.CENTER);
            return row;
        }
    }

    /** 상단 검색과 보기 전환, 가운데 일/월/년 화면, 오른쪽 일과 목록, 아래쪽 진행 중 일정 카드로 구성된 메인 창. */
    public static class MainFrame extends JFrame {
        private final ScheduleController controller;
        private final SystemTimer systemTimer;

        private LocalDate selectedDate = LocalDate.now();
        private String currentViewMode = "DAY";

        private JTextField searchField;
        private JPopupMenu searchPopup;
        private AnimatedSegmentedControl viewToggleButtons;
        private JLabel lblLiveClock;

        private SmoothCollapsiblePanel notificationBannerDrawer;
        private JLabel lblBannerNotificationText;
        private ScheduleDTO lastNotifiedSchedule;
        private TrayIcon trayIcon;

        private ModernButton btnNotificationTest;
        private ScheduleDTO notificationTestTarget;
        private LocalDateTime notificationTestOriginalTrigger;
        private LocalDate notificationTestReturnDate;
        private javax.swing.Timer notificationTestEndTimer;

        private CardLayout centerCardLayout;
        private JPanel centerCardContainer;
        private CircularCanvasPanel circularCanvasPanel;
        private MonthCalendarPanel monthCalendarPanel;
        private YearCalendarPanel yearCalendarPanel;

        private JLabel lblCurrentDateTitle;
        private JPanel refreshSyncRow;
        private ModernButton btnRefreshSync;
        private JLabel lblRotateStatusText;

        private SmoothCollapsiblePanel rightTimelineDrawer;
        private JPanel timelineListContainer;
        private JLabel lblDrawerSummary;
        private ModernButton btnToggleRightDrawer;

        private JLabel lblBottomCardHeader;
        private JLabel lblBottomScheduleTitle;
        private JLabel lblBottomScheduleLocation;
        private JLabel lblBottomRemainingCaption;
        private JLabel lblBottomRemainingValue;
        private JProgressBar ongoingProgressBar;
        private SmoothCollapsiblePanel bottomExpandableDrawer;
        private JPanel bottomExpandedContent;
        private ModernButton btnToggleBottomDetail;
        private ModernButton btnAIPrompt;
        private ModernButton btnAddSchedule;

        public MainFrame(ScheduleController controller) {
            super("ChronoCircle — 24시간 원형 대시보드 스마트 스케줄러");
            this.controller = controller;
            this.controller.setMainFrame(this);

            this.systemTimer = new SystemTimer(this::onSystemTimerTick);

            setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            setMinimumSize(new Dimension(1020, 760));
            setSize(1220, 820);
            setLocationRelativeTo(null);
            setLayout(new BorderLayout());
            getContentPane().setBackground(BG_MAIN);

            buildTopNavigationAndNotificationBanner();
            buildCenterViewsAndSideDrawer();
            buildBottomStatusAndActionArea();

            refreshAllViews();
            installTrayIcon();
            // 시작할 때는 PC의 실제 시각을 그대로 쓴다. 시각을 옮기는 것은 [알림 테스트] 중 몇 초뿐이다.
            this.systemTimer.start();
        }

        private void installTrayIcon() {
            if (!SystemTray.isSupported()) return;

            PopupMenu menu = new PopupMenu();
            MenuItem openItem = new MenuItem("ChronoCircle 열기");
            openItem.addActionListener(e -> bringToFront());
            MenuItem exitItem = new MenuItem("종료");
            exitItem.addActionListener(e -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));
            menu.add(openItem);
            menu.addSeparator();
            menu.add(exitItem);

            trayIcon = new TrayIcon(createTrayImage(), "ChronoCircle 일정 알림", menu);
            trayIcon.setImageAutoSize(true);
            // 트레이 아이콘 더블 클릭과 알림 풍선 클릭이 모두 이 리스너로 들어온다
            trayIcon.addActionListener(e -> SwingUtilities.invokeLater(() -> {
                bringToFront();
                if (lastNotifiedSchedule != null) {
                    new ScheduleDetailDialog(MainFrame.this, controller, lastNotifiedSchedule).setVisible(true);
                }
            }));
            try {
                SystemTray.getSystemTray().add(trayIcon);
            } catch (AWTException e) {
                trayIcon = null;
                return;
            }
            addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    if (trayIcon != null) SystemTray.getSystemTray().remove(trayIcon);
                }
            });
        }

        private void bringToFront() {
            setVisible(true);
            setExtendedState(getExtendedState() & ~Frame.ICONIFIED);
            toFront();
            requestFocus();
        }

        private static Image createTrayImage() {
            BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(PRIMARY_BLUE);
            g.fillOval(1, 1, 30, 30);
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawOval(6, 6, 20, 20);
            g.drawLine(16, 16, 16, 9);
            g.drawLine(16, 16, 21, 19);
            g.dispose();
            return img;
        }

        public LocalDate getSelectedDate() {
            return selectedDate;
        }

        public CircularCanvasPanel getCircularCanvasPanel() {
            return circularCanvasPanel;
        }

        public MonthCalendarPanel getMonthCalendarPanel() {
            return monthCalendarPanel;
        }

        public YearCalendarPanel getYearCalendarPanel() {
            return yearCalendarPanel;
        }

        public SmoothCollapsiblePanel getRightTimelineDrawer() {
            return rightTimelineDrawer;
        }

        private void buildTopNavigationAndNotificationBanner() {
            JPanel northWrapper = new JPanel(new BorderLayout());
            northWrapper.setBackground(Color.WHITE);

            JPanel topBar = new JPanel(new BorderLayout(16, 0));
            topBar.setBackground(Color.WHITE);
            topBar.setBorder(BorderFactory.createCompoundBorder(
                    new MatteBorder(0, 0, 1, 0, BORDER_COLOR),
                    new EmptyBorder(12, 26, 12, 26)
            ));

            JPanel brandPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
            brandPanel.setOpaque(false);
            JLabel logoIcon = new JLabel() {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(PRIMARY_BLUE);
                    g2.setStroke(new BasicStroke(2.4f));
                    g2.drawOval(2, 2, 24, 24);
                    g2.drawLine(14, 7, 14, 14);
                    g2.drawLine(14, 14, 19, 14);
                    g2.fillOval(21, 3, 5, 5);
                    g2.dispose();
                }
            };
            logoIcon.setPreferredSize(new Dimension(28, 28));
            JLabel brandTitle = new JLabel("ChronoCircle");
            brandTitle.setFont(uiFont(Font.BOLD, 20));
            brandTitle.setForeground(TEXT_PRIMARY);
            brandPanel.add(logoIcon);
            brandPanel.add(brandTitle);
            topBar.add(brandPanel, BorderLayout.WEST);

            JPanel centerSearchWrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
            centerSearchWrap.setOpaque(false);

            RoundedCardPanel searchBox = new RoundedCardPanel(20, BG_MAIN, BORDER_COLOR);
            searchBox.setLayout(new BorderLayout(8, 0));
            searchBox.setBorder(new EmptyBorder(6, 14, 6, 14));
            searchBox.setPreferredSize(new Dimension(370, 38));

            searchField = new JTextField();
            searchField.setOpaque(false);
            searchField.setBorder(null);
            searchField.setFont(uiFont(Font.PLAIN, 13));
            searchField.setForeground(TEXT_PRIMARY);
            searchField.setToolTipText("제목, 장소, 설명 키워드로 일정을 즉시 검색합니다 (Enter 또는 타이핑)");

            JLabel searchHintIcon = new JLabel("🔍");
            searchHintIcon.setFont(uiFont(Font.PLAIN, 13));
            searchHintIcon.setForeground(TEXT_MUTED);
            searchHintIcon.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            searchHintIcon.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    triggerSearchPopup(true);
                }
            });

            searchBox.add(searchField, BorderLayout.CENTER);
            searchBox.add(searchHintIcon, BorderLayout.EAST);

            searchPopup = new JPopupMenu();
            searchPopup.setBackground(Color.WHITE);
            searchPopup.setBorder(new LineBorder(PRIMARY_BORDER, 1, true));
            searchPopup.setFocusable(false);

            searchField.addActionListener(e -> triggerSearchPopup(true));
            searchField.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { triggerSearchPopup(false); }
                @Override public void removeUpdate(DocumentEvent e) { triggerSearchPopup(false); }
                @Override public void changedUpdate(DocumentEvent e) { triggerSearchPopup(false); }
            });

            centerSearchWrap.add(searchBox);
            topBar.add(centerSearchWrap, BorderLayout.CENTER);

            JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
            rightControls.setOpaque(false);

            lblLiveClock = new JLabel("🕒 " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
            lblLiveClock.setFont(uiFont(Font.BOLD, 12));
            lblLiveClock.setForeground(PRIMARY_BLUE);
            lblLiveClock.setBorder(new EmptyBorder(0, 4, 0, 4));
            lblLiveClock.setToolTipText("현재 PC 시각");

            btnToggleRightDrawer = new ModernButton("📋 한눈에 보기 탭 닫기",
                    PRIMARY_LIGHT_BG, new Color(0xE0, 0xE7, 0xFF), PRIMARY_BLUE, PRIMARY_BORDER, 10);
            btnToggleRightDrawer.setFont(uiFont(Font.BOLD, 12));
            btnToggleRightDrawer.setPreferredSize(new Dimension(148, 36));
            btnToggleRightDrawer.addActionListener(e -> {
                rightTimelineDrawer.toggle();
                boolean exp = rightTimelineDrawer.isExpanded();
                btnToggleRightDrawer.setText(exp ? "📋 한눈에 보기 탭 닫기" : "📋 한눈에 보기 탭 열기");
            });

            viewToggleButtons = new AnimatedSegmentedControl(this::switchViewMode);

            btnNotificationTest = new ModernButton("알림 테스트", Color.WHITE, BG_SUBTLE, INDIGO_PURPLE, PRIMARY_BORDER, 10);
            btnNotificationTest.setFont(uiFont(Font.BOLD, 12));
            btnNotificationTest.setPreferredSize(new Dimension(92, 36));
            btnNotificationTest.setToolTipText("다음 알림 시각 직전으로 잠시 이동해 실제 알림(상단 배너 + 트레이)이 뜨는지 확인합니다.");
            btnNotificationTest.addActionListener(e -> startNotificationTest());

            ModernButton btnSettings = new ModernButton("설정", Color.WHITE, BG_SUBTLE, PRIMARY_BLUE, PRIMARY_BORDER, 10);
            btnSettings.setFont(uiFont(Font.BOLD, 12));
            btnSettings.setPreferredSize(new Dimension(60, 36));
            btnSettings.setToolTipText("Gemini API 키, 시작 시 샘플 일정 배치");
            btnSettings.addActionListener(e -> showSettingsMenu(btnSettings));

            rightControls.add(btnNotificationTest);
            rightControls.add(btnSettings);
            rightControls.add(lblLiveClock);
            rightControls.add(btnToggleRightDrawer);
            rightControls.add(viewToggleButtons);
            topBar.add(rightControls, BorderLayout.EAST);

            northWrapper.add(topBar, BorderLayout.NORTH);

            RoundedCardPanel bannerCard = new RoundedCardPanel(0, new Color(0xEE, 0xF2, 0xFF), new Color(0xC7, 0xD2, 0xFE));
            bannerCard.setLayout(new BorderLayout(12, 0));
            bannerCard.setBorder(new EmptyBorder(8, 26, 8, 26));

            lblBannerNotificationText = new JLabel("🔔 [스마트 알림] 예정된 일정이 곧 시작됩니다.");
            lblBannerNotificationText.setFont(uiFont(Font.BOLD, 13));
            lblBannerNotificationText.setForeground(INDIGO_PURPLE);
            lblBannerNotificationText.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            lblBannerNotificationText.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (lastNotifiedSchedule != null) {
                        new ScheduleDetailDialog(MainFrame.this, controller, lastNotifiedSchedule).setVisible(true);
                    }
                }
            });

            JPanel bannerBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            bannerBtns.setOpaque(false);
            ModernButton btnViewNotiDetail = new ModernButton("상세 보기", PRIMARY_BLUE, PRIMARY_BLUE_HOVER, Color.WHITE, null, 8);
            btnViewNotiDetail.setFont(uiFont(Font.BOLD, 11));
            btnViewNotiDetail.setPreferredSize(new Dimension(80, 26));
            btnViewNotiDetail.addActionListener(e -> {
                if (lastNotifiedSchedule != null) {
                    new ScheduleDetailDialog(MainFrame.this, controller, lastNotifiedSchedule).setVisible(true);
                }
            });

            ModernButton btnCloseBanner = new ModernButton("접기 ▲", Color.WHITE, BG_SUBTLE, TEXT_SECONDARY, BORDER_COLOR, 8);
            btnCloseBanner.setFont(uiFont(Font.BOLD, 11));
            btnCloseBanner.setPreferredSize(new Dimension(68, 26));
            btnCloseBanner.addActionListener(e -> notificationBannerDrawer.setExpanded(false, true));

            bannerBtns.add(btnViewNotiDetail);
            bannerBtns.add(btnCloseBanner);

            bannerCard.add(lblBannerNotificationText, BorderLayout.CENTER);
            bannerCard.add(bannerBtns, BorderLayout.EAST);

            notificationBannerDrawer = new SmoothCollapsiblePanel(
                    bannerCard, SmoothCollapsiblePanel.Direction.VERTICAL, 44, false);
            northWrapper.add(notificationBannerDrawer, BorderLayout.SOUTH);

            add(northWrapper, BorderLayout.NORTH);
        }

        private void buildCenterViewsAndSideDrawer() {
            JPanel centerOuter = new JPanel(new BorderLayout(0, 0));
            centerOuter.setBackground(BG_MAIN);

            centerCardLayout = new CardLayout();
            centerCardContainer = new JPanel(centerCardLayout);
            centerCardContainer.setOpaque(false);

            JPanel dayViewPanel = new JPanel(new BorderLayout(0, 4));
            dayViewPanel.setOpaque(false);
            dayViewPanel.setBorder(new EmptyBorder(14, 24, 6, 16));

            JPanel dayNorth = new JPanel();
            dayNorth.setOpaque(false);
            dayNorth.setLayout(new BoxLayout(dayNorth, BoxLayout.Y_AXIS));

            JPanel dateNavRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 2));
            dateNavRow.setOpaque(false);

            ModernButton btnPrevDay = new ModernButton("‹", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 10);
            btnPrevDay.setPreferredSize(new Dimension(36, 36));
            btnPrevDay.setFont(uiFont(Font.BOLD, 16));
            btnPrevDay.addActionListener(e -> changeSelectedDate(selectedDate.minusDays(1)));

            lblCurrentDateTitle = new JLabel("", SwingConstants.CENTER);
            lblCurrentDateTitle.setFont(uiFont(Font.BOLD, 24));
            lblCurrentDateTitle.setForeground(TEXT_PRIMARY);

            ModernButton btnNextDay = new ModernButton("›", Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 10);
            btnNextDay.setPreferredSize(new Dimension(36, 36));
            btnNextDay.setFont(uiFont(Font.BOLD, 16));
            btnNextDay.addActionListener(e -> changeSelectedDate(selectedDate.plusDays(1)));

            ModernButton btnTodayJump = new ModernButton("오늘", Color.WHITE, PRIMARY_LIGHT_BG, PRIMARY_BLUE, PRIMARY_BORDER, 10);
            btnTodayJump.setFont(uiFont(Font.BOLD, 11));
            btnTodayJump.setPreferredSize(new Dimension(72, 30));
            btnTodayJump.setToolTipText("오늘 날짜와 PC의 실제 시각으로 돌아갑니다.");
            btnTodayJump.addActionListener(e -> {
                systemTimer.resetSimulationOffset();
                changeSelectedDate(LocalDate.now());
                controller.resyncDashboardToCurrentTime(circularCanvasPanel, systemTimer);
            });

            dateNavRow.add(btnPrevDay);
            dateNavRow.add(lblCurrentDateTitle);
            dateNavRow.add(btnNextDay);
            dateNavRow.add(btnTodayJump);
            dayNorth.add(dateNavRow);

            refreshSyncRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 4));
            refreshSyncRow.setOpaque(false);
            refreshSyncRow.setPreferredSize(new Dimension(480, 38));

            btnRefreshSync = new ModernButton("↻ 현재 시각 동기화 (Refresh)",
                    Color.WHITE, PRIMARY_LIGHT_BG, PRIMARY_BLUE, PRIMARY_BORDER, 18);
            btnRefreshSync.setFont(uiFont(Font.BOLD, 12));
            btnRefreshSync.setPreferredSize(new Dimension(198, 30));
            btnRefreshSync.addActionListener(e -> controller.resyncDashboardToCurrentTime(circularCanvasPanel, systemTimer));

            lblRotateStatusText = new JLabel("실시간 자동 트래킹 중 (드래그/휠로 미래 일정 프리뷰)");
            lblRotateStatusText.setFont(uiFont(Font.PLAIN, 12));
            lblRotateStatusText.setForeground(TEXT_MUTED);

            refreshSyncRow.add(btnRefreshSync);
            refreshSyncRow.add(lblRotateStatusText);
            btnRefreshSync.setVisible(false);
            dayNorth.add(refreshSyncRow);

            dayViewPanel.add(dayNorth, BorderLayout.NORTH);

            circularCanvasPanel = new CircularCanvasPanel(
                    controller,
                    systemTimer,
                    () -> {
                        updateSyncBannerState(true);
                        updateBottomOngoingCard();
                    },
                    schedule -> new ScheduleDetailDialog(MainFrame.this, controller, schedule).setVisible(true)
            );
            dayViewPanel.add(circularCanvasPanel, BorderLayout.CENTER);

            monthCalendarPanel = new MonthCalendarPanel(
                    controller,
                    selectedDate,
                    clickedDate -> {
                        selectedDate = clickedDate;
                        circularCanvasPanel.setCurrentDate(clickedDate);
                        if (!rightTimelineDrawer.isExpanded()) {
                            rightTimelineDrawer.setExpanded(true, true);
                            btnToggleRightDrawer.setText("📋 한눈에 보기 탭 닫기");
                        }
                        refreshSideTimelineDrawer();
                        updateBottomOngoingCard();
                    },
                    doubleClickedDate -> {
                        selectedDate = doubleClickedDate;
                        viewToggleButtons.selectMode("DAY", true);
                    }
            );

            yearCalendarPanel = new YearCalendarPanel(
                    controller,
                    selectedDate.getYear(),
                    dateToJump -> {
                        selectedDate = dateToJump;
                        viewToggleButtons.selectMode("DAY", true);
                    },
                    ymToJump -> {
                        selectedDate = ymToJump.atDay(1);
                        viewToggleButtons.selectMode("MONTH", true);
                    }
            );

            centerCardContainer.add(dayViewPanel, "DAY");
            centerCardContainer.add(monthCalendarPanel, "MONTH");
            centerCardContainer.add(yearCalendarPanel, "YEAR");

            centerOuter.add(centerCardContainer, BorderLayout.CENTER);

            JPanel drawerCard = new JPanel(new BorderLayout(0, 10));
            drawerCard.setBackground(Color.WHITE);
            drawerCard.setBorder(BorderFactory.createCompoundBorder(
                    new MatteBorder(0, 1, 0, 0, BORDER_COLOR),
                    new EmptyBorder(16, 16, 16, 16)
            ));

            JPanel drawerHead = new JPanel(new BorderLayout(0, 4));
            drawerHead.setOpaque(false);
            JLabel lblDrawerTitle = new JLabel("📌 한눈에 보는 일과 타임라인");
            lblDrawerTitle.setFont(uiFont(Font.BOLD, 15));
            lblDrawerTitle.setForeground(TEXT_PRIMARY);
            lblDrawerSummary = new JLabel("항목에 마우스를 올리면 원형 시계가 회전합니다.");
            lblDrawerSummary.setFont(uiFont(Font.PLAIN, 11));
            lblDrawerSummary.setForeground(TEXT_MUTED);
            drawerHead.add(lblDrawerTitle, BorderLayout.NORTH);
            drawerHead.add(lblDrawerSummary, BorderLayout.SOUTH);
            drawerCard.add(drawerHead, BorderLayout.NORTH);

            timelineListContainer = new JPanel();
            timelineListContainer.setLayout(new BoxLayout(timelineListContainer, BoxLayout.Y_AXIS));
            timelineListContainer.setBackground(Color.WHITE);

            JScrollPane drawerScroll = new JScrollPane(timelineListContainer);
            drawerScroll.setBorder(null);
            drawerScroll.getVerticalScrollBar().setUnitIncrement(14);
            drawerCard.add(drawerScroll, BorderLayout.CENTER);

            rightTimelineDrawer = new SmoothCollapsiblePanel(
                    drawerCard, SmoothCollapsiblePanel.Direction.HORIZONTAL, 320, true);
            centerOuter.add(rightTimelineDrawer, BorderLayout.EAST);

            add(centerOuter, BorderLayout.CENTER);
        }

        private void buildBottomStatusAndActionArea() {
            JPanel southContainer = new JPanel(new BorderLayout(18, 0));
            southContainer.setBackground(BG_MAIN);
            southContainer.setBorder(new EmptyBorder(6, 26, 18, 26));

            RoundedCardPanel currentCard = new RoundedCardPanel(18, Color.WHITE, BORDER_COLOR);
            currentCard.setLayout(new BorderLayout(0, 8));
            currentCard.setBorder(new EmptyBorder(16, 22, 16, 22));

            JPanel mainCardRow = new JPanel(new BorderLayout(16, 0));
            mainCardRow.setOpaque(false);

            JPanel leftInfo = new JPanel();
            leftInfo.setOpaque(false);
            leftInfo.setLayout(new BoxLayout(leftInfo, BoxLayout.Y_AXIS));

            JPanel headLine = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            headLine.setOpaque(false);
            lblBottomCardHeader = new JLabel("💡 현재 진행 중인 일정");
            lblBottomCardHeader.setFont(uiFont(Font.BOLD, 13));
            lblBottomCardHeader.setForeground(TEXT_PRIMARY);

            btnToggleBottomDetail = new ModernButton("진행률 & 상세 펼치기 ▲",
                    BG_SUBTLE, new Color(0xE2, 0xE8, 0xF0), TEXT_SECONDARY, null, 8);
            btnToggleBottomDetail.setFont(uiFont(Font.BOLD, 11));
            btnToggleBottomDetail.setPreferredSize(new Dimension(150, 22));
            btnToggleBottomDetail.addActionListener(e -> {
                bottomExpandableDrawer.toggle();
                boolean exp = bottomExpandableDrawer.isExpanded();
                btnToggleBottomDetail.setText(exp ? "상세 브리핑 접기 ▼" : "진행률 & 상세 펼치기 ▲");
            });

            headLine.add(lblBottomCardHeader);
            headLine.add(Box.createHorizontalStrut(8));
            headLine.add(btnToggleBottomDetail);
            headLine.setAlignmentX(Component.LEFT_ALIGNMENT);
            leftInfo.add(headLine);
            leftInfo.add(Box.createVerticalStrut(6));

            lblBottomScheduleTitle = new JLabel("제목: 소프트웨어공학 특강 (11:00 ~ 13:00)");
            lblBottomScheduleTitle.setFont(uiFont(Font.BOLD, 15));
            lblBottomScheduleTitle.setForeground(TEXT_PRIMARY);
            lblBottomScheduleTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
            leftInfo.add(lblBottomScheduleTitle);
            leftInfo.add(Box.createVerticalStrut(4));

            lblBottomScheduleLocation = new JLabel("📍 장소: 공대 7호관");
            lblBottomScheduleLocation.setFont(uiFont(Font.PLAIN, 13));
            lblBottomScheduleLocation.setForeground(TEXT_SECONDARY);
            lblBottomScheduleLocation.setAlignmentX(Component.LEFT_ALIGNMENT);
            leftInfo.add(lblBottomScheduleLocation);

            mainCardRow.add(leftInfo, BorderLayout.CENTER);

            JPanel rightRemain = new JPanel(new BorderLayout(16, 0));
            rightRemain.setOpaque(false);
            JSeparator vSep = new JSeparator(SwingConstants.VERTICAL);
            vSep.setForeground(BORDER_COLOR);
            vSep.setPreferredSize(new Dimension(2, 54));
            rightRemain.add(vSep, BorderLayout.WEST);

            JPanel remainTextCol = new JPanel();
            remainTextCol.setOpaque(false);
            remainTextCol.setLayout(new BoxLayout(remainTextCol, BoxLayout.Y_AXIS));
            remainTextCol.setBorder(new EmptyBorder(4, 8, 4, 16));

            lblBottomRemainingCaption = new JLabel("남은 시간:");
            lblBottomRemainingCaption.setFont(uiFont(Font.PLAIN, 12));
            lblBottomRemainingCaption.setForeground(TEXT_MUTED);
            lblBottomRemainingValue = new JLabel("42분 남음");
            lblBottomRemainingValue.setFont(uiFont(Font.BOLD, 22));
            lblBottomRemainingValue.setForeground(PRIMARY_BLUE);

            remainTextCol.add(lblBottomRemainingCaption);
            remainTextCol.add(Box.createVerticalStrut(2));
            remainTextCol.add(lblBottomRemainingValue);
            rightRemain.add(remainTextCol, BorderLayout.CENTER);

            mainCardRow.add(rightRemain, BorderLayout.EAST);
            currentCard.add(mainCardRow, BorderLayout.CENTER);

            bottomExpandedContent = new JPanel(new BorderLayout(12, 6));
            bottomExpandedContent.setOpaque(false);
            bottomExpandedContent.setBorder(BorderFactory.createCompoundBorder(
                    new MatteBorder(1, 0, 0, 0, BORDER_COLOR),
                    new EmptyBorder(10, 2, 2, 2)
            ));

            ongoingProgressBar = new JProgressBar(0, 100);
            ongoingProgressBar.setValue(65);
            ongoingProgressBar.setStringPainted(true);
            ongoingProgressBar.setFont(uiFont(Font.BOLD, 11));
            ongoingProgressBar.setForeground(PRIMARY_BLUE);
            ongoingProgressBar.setBackground(PRIMARY_LIGHT_BG);
            ongoingProgressBar.setPreferredSize(new Dimension(260, 20));
            bottomExpandedContent.add(ongoingProgressBar, BorderLayout.CENTER);

            bottomExpandableDrawer = new SmoothCollapsiblePanel(
                    bottomExpandedContent, SmoothCollapsiblePanel.Direction.VERTICAL, 44, false);
            currentCard.add(bottomExpandableDrawer, BorderLayout.SOUTH);

            southContainer.add(currentCard, BorderLayout.CENTER);

            JPanel actionBtnsPanel = new JPanel(new GridLayout(2, 1, 0, 10));
            actionBtnsPanel.setOpaque(false);
            actionBtnsPanel.setPreferredSize(new Dimension(225, 102));

            btnAIPrompt = new ModernButton("💬  AI 프롬프트 등록",
                    PRIMARY_BLUE, PRIMARY_BLUE_HOVER, Color.WHITE, null, 14);
            btnAIPrompt.setFont(uiFont(Font.BOLD, 14));
            btnAIPrompt.addActionListener(e -> {
                PromptInputModal modal = new PromptInputModal(MainFrame.this, controller, selectedDate);
                modal.setVisible(true);
            });

            btnAddSchedule = new ModernButton("＋  일반 일정 등록",
                    Color.WHITE, BG_SUBTLE, TEXT_PRIMARY, BORDER_COLOR, 14);
            btnAddSchedule.setFont(uiFont(Font.BOLD, 14));
            btnAddSchedule.addActionListener(e -> {
                ScheduleFormDialog dlg = new ScheduleFormDialog(MainFrame.this, controller, null, null, selectedDate);
                dlg.setVisible(true);
            });

            actionBtnsPanel.add(btnAIPrompt);
            actionBtnsPanel.add(btnAddSchedule);
            southContainer.add(actionBtnsPanel, BorderLayout.EAST);

            add(southContainer, BorderLayout.SOUTH);
        }

        private void switchViewMode(String modeKey) {
            this.currentViewMode = modeKey;
            centerCardLayout.show(centerCardContainer, modeKey);
            refreshAllViews();
        }

        public void changeSelectedDate(LocalDate newDate) {
            this.selectedDate = newDate;
            refreshAllViews();
        }

        /** @param rotatedByUser true면 [Refresh] 버튼을 표시하고, false면 숨긴다 */
        public void updateSyncBannerState(boolean rotatedByUser) {
            if (rotatedByUser || systemTimer.isAutoRefreshPaused()) {
                btnRefreshSync.setVisible(true);
                LocalTime previewT = circularCanvasPanel.getPreviewedTimeAtTop();
                lblRotateStatusText.setText(String.format("타임라인 회전 중 (탐색 시각 %s)",
                        previewT.format(DateTimeFormatter.ofPattern("HH:mm"))));
                lblRotateStatusText.setForeground(PRIMARY_BLUE);
            } else {
                btnRefreshSync.setVisible(false);
                lblRotateStatusText.setText("실시간 자동 트래킹 중 (드래그/휠로 미래 일정 프리뷰)");
                lblRotateStatusText.setForeground(TEXT_MUTED);
            }
            refreshSyncRow.revalidate();
            refreshSyncRow.repaint();
        }

        private void onSystemTimerTick() {
            LocalDateTime now = systemTimer.now();
            lblLiveClock.setText(String.format("🕒 %s %s",
                    now.format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                    notificationTestTarget != null ? "(알림 테스트 중)" : systemTimer.isSimulated() ? "(시뮬레이션)" : ""));

            controller.checkAndDispatchNotifications(now);

            if (!systemTimer.isAutoRefreshPaused()) {
                circularCanvasPanel.repaint();
                updateBottomOngoingCard();
            }
        }

        /**
         * 화면 상단 알림 배너를 펼치고, 시스템 트레이를 쓸 수 있으면 트레이 알림도 띄운다.
         *
         * @param s 알림 대상 일정
         */
        public void dispatchNotificationUI(ScheduleDTO s) {
            this.lastNotifiedSchedule = s;
            String msg = String.format("🔔 [일정 알림] '%s' (%s, 장소: %s) 시작 %s 전입니다! (클릭하여 상세 보기)",
                    s.title, s.getShortTimeRangeText(),
                    s.location.isEmpty() ? "미지정" : s.location,
                    ScheduleDTO.formatMinutes(s.notificationLeadMinutes));
            lblBannerNotificationText.setText(msg);
            notificationBannerDrawer.setExpanded(true, true);

            if (notificationTestTarget != null && Objects.equals(notificationTestTarget.id, s.id)) {
                // 테스트 알림이 실제로 발송됐다. 배너를 볼 시간을 준 뒤 실제 시각으로 돌아간다.
                scheduleNotificationTestEnd(6000);
            }

            if (trayIcon != null) {
                trayIcon.displayMessage("ChronoCircle 일정 알림",
                        String.format("%s (%s, %s)", s.title, s.getShortTimeRangeText(),
                                s.location.isEmpty() ? "장소 미지정" : s.location),
                        TrayIcon.MessageType.INFO);
            }
        }

        private void showSettingsMenu(Component invoker) {
            JPopupMenu menu = new JPopupMenu();
            menu.setBackground(Color.WHITE);
            menu.setBorder(new LineBorder(BORDER_COLOR, 1, true));

            JMenuItem itemKey = new JMenuItem("Gemini API 키 설정…");
            itemKey.setFont(uiFont(Font.BOLD, 12));
            itemKey.addActionListener(e -> new GeminiKeySettingsDialog(this).setVisible(true));

            JCheckBoxMenuItem itemAlign = new JCheckBoxMenuItem("시작할 때 오늘 샘플 일정을 현재 시각에 맞추기",
                    AppSettings.isAlignSamplesOnStartup());
            itemAlign.setFont(uiFont(Font.PLAIN, 12));
            itemAlign.addActionListener(e -> {
                try {
                    AppSettings.setBoolean(AppSettings.ALIGN_SAMPLES_ON_STARTUP, itemAlign.isSelected());
                } catch (IOException ex) {
                    JOptionPane.showMessageDialog(this, "설정을 저장하지 못했습니다: " + ex.getMessage(),
                            "설정", JOptionPane.WARNING_MESSAGE);
                }
            });

            JMenuItem itemAlignNow = new JMenuItem("지금 오늘 샘플 일정을 현재 시각에 맞추기");
            itemAlignNow.setFont(uiFont(Font.PLAIN, 12));
            itemAlignNow.addActionListener(e -> alignSamplesNow());

            menu.add(itemKey);
            menu.addSeparator();
            menu.add(itemAlign);
            menu.add(itemAlignNow);
            menu.show(invoker, 0, invoker.getHeight() + 4);
        }

        /** 오늘 샘플 일정을 실제 현재 시각 기준으로 다시 배치하고 오늘 화면으로 이동한다. */
        public void alignSamplesNow() {
            int n = controller.getRepository().alignTodaySamplesToNow(LocalDateTime.now());
            systemTimer.resetSimulationOffset();
            changeSelectedDate(LocalDate.now());
            controller.resyncDashboardToCurrentTime(circularCanvasPanel, systemTimer);
            showStatusAfterReset("오늘 샘플 일정 " + n + "건을 현재 시각 기준으로 다시 배치했습니다.", SUCCESS_GREEN);
        }

        /** 대시보드가 현재 시각으로 돌아가는 애니메이션(약 0.4초)이 끝난 뒤 상태 문구를 보여 준다. */
        private void showStatusAfterReset(String text, Color color) {
            javax.swing.Timer t = new javax.swing.Timer(500, e -> {
                lblRotateStatusText.setText(text);
                lblRotateStatusText.setForeground(color);
            });
            t.setRepeats(false);
            t.start();
        }

        /**
         * 다음 알림 시각 3초 전으로 시계를 옮겨 실제 알림 경로(타이머 → 알림 검사 → 배너·트레이)가 동작하는지 확인한다.
         * 알림이 뜨면 몇 초 뒤 실제 시각으로 돌아가고, 일정의 알림 상태는 테스트 전으로 되돌린다.
         */
        public void startNotificationTest() {
            if (notificationTestTarget != null) return;
            LocalDateTime realNow = LocalDateTime.now();
            ScheduleDTO target = controller.findNextNotificationTarget(realNow);
            if (target == null) {
                int choice = JOptionPane.showConfirmDialog(this,
                        "앞으로 울릴 알림이 없습니다.\n오늘 샘플 일정을 현재 시각에 맞춰 다시 배치한 뒤 테스트할까요?",
                        "알림 테스트", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (choice != JOptionPane.YES_OPTION) return;
                alignSamplesNow();
                target = controller.findNextNotificationTarget(realNow);
                if (target == null) return;
            }

            notificationTestTarget = target;
            notificationTestOriginalTrigger = target.nextNotificationTime;
            notificationTestReturnDate = selectedDate;
            btnNotificationTest.setEnabled(false);
            btnNotificationTest.setText("테스트 중…");

            LocalDateTime triggerAt = target.nextNotificationTime.truncatedTo(ChronoUnit.MINUTES);
            systemTimer.setSimulationTarget(triggerAt.minusSeconds(3));
            if (!selectedDate.equals(triggerAt.toLocalDate())) {
                changeSelectedDate(triggerAt.toLocalDate());
            }
            controller.resyncDashboardToCurrentTime(circularCanvasPanel, systemTimer);
            showStatusAfterReset(String.format("알림 테스트: '%s' 알림 시각(%s) 직전으로 이동했습니다.",
                    target.title, triggerAt.format(DateTimeFormatter.ofPattern("M/d HH:mm"))), INDIGO_PURPLE);

            // 알림이 오지 않아도 15초 뒤에는 실제 시각으로 돌아간다.
            scheduleNotificationTestEnd(15000);
        }

        private void scheduleNotificationTestEnd(int delayMs) {
            if (notificationTestEndTimer != null) notificationTestEndTimer.stop();
            notificationTestEndTimer = new javax.swing.Timer(delayMs, e -> endNotificationTest());
            notificationTestEndTimer.setRepeats(false);
            notificationTestEndTimer.start();
        }

        /** 알림 테스트를 끝내고 실제 시각과 원래 보던 날짜, 일정의 알림 상태를 되돌린다. */
        public void endNotificationTest() {
            if (notificationTestTarget == null) return;
            if (notificationTestEndTimer != null) notificationTestEndTimer.stop();
            ScheduleDTO target = notificationTestTarget;
            notificationTestTarget = null;

            controller.forgetDispatchedNotification(target.id, notificationTestOriginalTrigger);
            controller.getRepository().updateNextNotificationTime(target.id, notificationTestOriginalTrigger);
            systemTimer.resetSimulationOffset();
            if (notificationTestReturnDate != null && !notificationTestReturnDate.equals(selectedDate)) {
                changeSelectedDate(notificationTestReturnDate);
            }
            controller.resyncDashboardToCurrentTime(circularCanvasPanel, systemTimer);
            btnNotificationTest.setEnabled(true);
            btnNotificationTest.setText("알림 테스트");
            onSystemTimerTick();
        }

        public boolean isNotificationTestRunning() {
            return notificationTestTarget != null;
        }

        private void triggerSearchPopup(boolean showEmptyNotice) {
            String keyword = searchField.getText();
            if (keyword == null || keyword.trim().isEmpty()) {
                searchPopup.setVisible(false);
                return;
            }
            List<ScheduleSummary> results = controller.searchSchedulesByKeyword(
                    keyword, LocalDate.of(2020, 1, 1), LocalDate.of(2035, 12, 31));

            searchPopup.removeAll();
            JPanel listPanel = new JPanel();
            listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
            listPanel.setBackground(Color.WHITE);
            listPanel.setBorder(new EmptyBorder(6, 8, 6, 8));

            if (results.isEmpty()) {
                JLabel emptyLbl = new JLabel("검색 결과가 없습니다 — 다른 키워드로 재검색해 보세요.");
                emptyLbl.setFont(uiFont(Font.PLAIN, 12));
                emptyLbl.setForeground(TEXT_MUTED);
                emptyLbl.setBorder(new EmptyBorder(10, 12, 10, 12));
                listPanel.add(emptyLbl);
            } else {
                JLabel head = new JLabel(String.format("🔎 '%s' 검색 결과 (%d건)", keyword.trim(), results.size()));
                head.setFont(uiFont(Font.BOLD, 11));
                head.setForeground(PRIMARY_BLUE);
                head.setBorder(new EmptyBorder(4, 8, 6, 8));
                listPanel.add(head);

                DateTimeFormatter df = DateTimeFormatter.ofPattern("yyyy.MM.dd (E) HH:mm", Locale.KOREAN);
                for (ScheduleSummary sum : results) {
                    JPanel item = new JPanel(new BorderLayout(8, 2));
                    item.setBackground(Color.WHITE);
                    item.setBorder(BorderFactory.createCompoundBorder(
                            new MatteBorder(0, 0, 1, 0, BG_SUBTLE),
                            new EmptyBorder(7, 8, 7, 8)
                    ));
                    item.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

                    JLabel t = new JLabel(sum.title + (sum.location.isEmpty() ? "" : " · " + sum.location));
                    t.setFont(uiFont(Font.BOLD, 13));
                    t.setForeground(TEXT_PRIMARY);

                    JLabel sub = new JLabel(sum.startDateTime.format(df) + " | " + sum.matchedSnippet);
                    sub.setFont(uiFont(Font.PLAIN, 11));
                    sub.setForeground(TEXT_SECONDARY);

                    item.add(t, BorderLayout.NORTH);
                    item.add(sub, BorderLayout.SOUTH);

                    item.addMouseListener(new MouseAdapter() {
                        @Override
                        public void mouseEntered(MouseEvent e) { item.setBackground(PRIMARY_LIGHT_BG); }
                        @Override
                        public void mouseExited(MouseEvent e) { item.setBackground(Color.WHITE); }
                        @Override
                        public void mousePressed(MouseEvent e) {
                            searchPopup.setVisible(false);
                            selectedDate = sum.startDateTime.toLocalDate();
                            refreshAllViews();
                            Optional<ScheduleDTO> target = controller.getRepository().findById(sum.scheduleId);
                            target.ifPresent(dto -> new ScheduleDetailDialog(MainFrame.this, controller, dto).setVisible(true));
                        }
                    });
                    listPanel.add(item);
                }
            }

            searchPopup.add(listPanel);
            searchPopup.pack();
            searchPopup.setPopupSize(Math.max(370, searchField.getWidth() + 40), Math.min(320, listPanel.getPreferredSize().height + 12));
            searchPopup.show(searchField.getParent(), 0, searchField.getParent().getHeight() + 4);
        }

        /** 모든 보기(원형 대시보드, 달력, 일과 목록, 하단 카드)를 저장소 내용으로 다시 그린다. */
        public void refreshAllViews() {
            DateTimeFormatter titleFmt = DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREAN);
            lblCurrentDateTitle.setText(selectedDate.format(titleFmt));

            circularCanvasPanel.setCurrentDate(selectedDate);
            monthCalendarPanel.setSelectedDate(selectedDate);
            yearCalendarPanel.setYear(selectedDate.getYear());

            refreshSideTimelineDrawer();
            updateBottomOngoingCard();
            repaint();
        }

        private void refreshSideTimelineDrawer() {
            timelineListContainer.removeAll();
            List<ScheduleDTO> list = controller.getRepository().findByDate(selectedDate);
            LocalTime nowT = systemTimer.now().toLocalTime();
            LocalDateTime refNow = LocalDateTime.of(selectedDate, nowT);

            ScheduleDTO activePrimary = circularCanvasPanel.getActiveOrPreviewSchedule();
            ScheduleDTO immediateNext = circularCanvasPanel.getImmediateNextSchedule(activePrimary);

            lblDrawerSummary.setText(String.format("%s · 총 %d건 (클릭: 상세/수정, 호버: 회전 프리뷰)",
                    selectedDate.format(DateTimeFormatter.ofPattern("M월 d일(E)", Locale.KOREAN)), list.size()));

            if (list.isEmpty()) {
                JLabel empty = new JLabel("<html><div style='padding:16px;color:#94A3B8;'>이 날짜에 등록된 일정이 없습니다.<br/>우측 하단 버튼으로 새 일정을 등록해 보세요.</div></html>");
                empty.setFont(uiFont(Font.PLAIN, 12));
                timelineListContainer.add(empty);
            } else {
                Color nextTeal = new Color(0x0D, 0x94, 0x88);
                for (int i = 0; i < list.size(); i++) {
                    ScheduleDTO s = list.get(i);
                    boolean ongoing = s.isOngoingAt(refNow) || (activePrimary != null && Objects.equals(s.id, activePrimary.id) && !systemTimer.isAutoRefreshPaused());
                    boolean isImmediateNext = (immediateNext != null && Objects.equals(s.id, immediateNext.id));
                    boolean finished = !ongoing && !isImmediateNext && s.endDateTime.isBefore(refNow);

                    Color cardBg = ongoing
                            ? PRIMARY_LIGHT_BG
                            : (isImmediateNext ? new Color(0xF0, 0xFD, 0xFA) : (finished ? BG_MAIN : Color.WHITE));
                    Color cardBorder = ongoing
                            ? PRIMARY_BLUE
                            : (isImmediateNext ? nextTeal : BORDER_COLOR);
                    float strokeW = ongoing ? 2.6f : (isImmediateNext ? 2.0f : 1.2f);
                    Color stripeCol = ongoing ? PRIMARY_BLUE : (isImmediateNext ? nextTeal : null);

                    RoundedCardPanel itemCard = new RoundedCardPanel(12, cardBg, cardBorder, strokeW, stripeCol, ongoing);
                    itemCard.setLayout(new BorderLayout(8, 4));
                    itemCard.setBorder(new EmptyBorder(10, 14, 10, 12));
                    itemCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 86));
                    itemCard.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

                    String statusTag = ongoing
                            ? "▣ 현재 일정 (테두리 강조)"
                            : (isImmediateNext ? "⏭ 바로 다음 일정" : (finished ? "✓ 완료" : "이후 예정"));
                    Color statusCol = ongoing ? PRIMARY_BLUE : (isImmediateNext ? nextTeal : (finished ? TEXT_MUTED : TEXT_SECONDARY));

                    JPanel topLine = new JPanel(new BorderLayout());
                    topLine.setOpaque(false);
                    JLabel lblTime = new JLabel(s.getTimeRangeText());
                    lblTime.setFont(uiFont(Font.BOLD, 12));
                    lblTime.setForeground(ongoing ? PRIMARY_BLUE : TEXT_SECONDARY);

                    JLabel lblState = new JLabel(statusTag);
                    lblState.setFont(uiFont(Font.BOLD, 11));
                    lblState.setForeground(statusCol);
                    topLine.add(lblTime, BorderLayout.WEST);
                    topLine.add(lblState, BorderLayout.EAST);

                    JLabel lblTitle = new JLabel(s.title);
                    lblTitle.setFont(uiFont(Font.BOLD, 14));
                    lblTitle.setForeground(TEXT_PRIMARY);

                    JLabel lblLoc = new JLabel("📍 " + (s.location.isEmpty() ? "장소 미지정" : s.location)
                            + (s.notificationEnabled ? "  🔔 " + ScheduleDTO.formatMinutes(s.notificationLeadMinutes) + " 전" : ""));
                    lblLoc.setFont(uiFont(Font.PLAIN, 11));
                    lblLoc.setForeground(TEXT_MUTED);

                    itemCard.add(topLine, BorderLayout.NORTH);
                    itemCard.add(lblTitle, BorderLayout.CENTER);
                    itemCard.add(lblLoc, BorderLayout.SOUTH);

                    itemCard.addMouseListener(new MouseAdapter() {
                        @Override
                        public void mouseEntered(MouseEvent e) {
                            circularCanvasPanel.setHighlightedScheduleId(s.id);
                        }

                        @Override
                        public void mouseExited(MouseEvent e) {
                            circularCanvasPanel.setHighlightedScheduleId(null);
                        }

                        @Override
                        public void mouseClicked(MouseEvent e) {
                            if (SwingUtilities.isRightMouseButton(e)) {
                                circularCanvasPanel.smoothRotateToSchedule(s);
                            } else {
                                circularCanvasPanel.smoothRotateToSchedule(s);
                                new ScheduleDetailDialog(MainFrame.this, controller, s).setVisible(true);
                            }
                        }
                    });

                    timelineListContainer.add(itemCard);
                    timelineListContainer.add(Box.createVerticalStrut(8));

                    if (i < list.size() - 1) {
                        ScheduleDTO next = list.get(i + 1);
                        long gapMin = ChronoUnit.MINUTES.between(s.endDateTime, next.startDateTime);
                        if (gapMin >= 30) {
                            JLabel gapLabel = new JLabel(String.format("   ↕ 여유 시간 %s (%s ~ %s)",
                                    formatDurationKor(gapMin),
                                    s.endDateTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                                    next.startDateTime.format(DateTimeFormatter.ofPattern("HH:mm"))));
                            gapLabel.setFont(uiFont(Font.PLAIN, 11));
                            gapLabel.setForeground(new Color(0x0D, 0x94, 0x88));
                            timelineListContainer.add(gapLabel);
                            timelineListContainer.add(Box.createVerticalStrut(8));
                        }
                    }
                }
            }
            timelineListContainer.revalidate();
            timelineListContainer.repaint();
        }

        private void updateBottomOngoingCard() {
            ScheduleDTO target = circularCanvasPanel.getActiveOrPreviewSchedule();
            LocalDateTime now = LocalDateTime.of(selectedDate, systemTimer.now().toLocalTime());

            if (target == null) {
                lblBottomCardHeader.setText("💡 금일 일정 안내");
                lblBottomScheduleTitle.setText("제목: 오늘 예정된 일정이 없습니다.");
                lblBottomScheduleLocation.setText("📍 우측 하단 [AI 프롬프트 등록] 또는 [일반 일정 등록]을 눌러 추가해 보세요.");
                lblBottomRemainingCaption.setText("일정 상태:");
                lblBottomRemainingValue.setText("일정 없음");
                ongoingProgressBar.setValue(0);
                ongoingProgressBar.setString("금일 등록된 일정 없음");
                return;
            }

            boolean ongoing = target.isOngoingAt(now);
            if (systemTimer.isAutoRefreshPaused()) {
                lblBottomCardHeader.setText("🔍 타임라인 회전 프리뷰 일정 (클릭 시 상세/수정)");
            } else if (ongoing) {
                lblBottomCardHeader.setText("💡 현재 진행 중인 일정");
            } else {
                lblBottomCardHeader.setText("⏭ 다음 예정 일정 브리핑");
            }

            ScheduleDTO nextAfterTarget = circularCanvasPanel.getImmediateNextSchedule(target);
            String nextInfo = (nextAfterTarget != null)
                    ? String.format("   |   ⏭ 바로 다음 일정: %s (%s)", nextAfterTarget.title, nextAfterTarget.getTimeRangeText())
                    : "   |   ⏭ 금일 이후 예정 일정 없음";
            lblBottomScheduleTitle.setText(String.format("제목: %s (%s)", target.title, target.getTimeRangeText()));
            lblBottomScheduleLocation.setText("📍 장소: " + (target.location.isEmpty() ? "미지정" : target.location) + nextInfo);

            if (ongoing) {
                long remainMin = Math.max(1, ChronoUnit.MINUTES.between(now, target.endDateTime));
                long totalMin = Math.max(1, ChronoUnit.MINUTES.between(target.startDateTime, target.endDateTime));
                long elapsedMin = Math.max(0, totalMin - remainMin);
                int pct = (int) Math.min(100, Math.round((elapsedMin * 100.0) / totalMin));

                lblBottomRemainingCaption.setText("남은 시간:");
                lblBottomRemainingValue.setText(formatDurationKor(remainMin) + " 남음");
                ongoingProgressBar.setValue(pct);
                ongoingProgressBar.setString(String.format("현재 일정 진행률 %d%% (경과 %s / 총 %s)",
                        pct, formatDurationKor(elapsedMin), formatDurationKor(totalMin)));
            } else if (target.startDateTime.isAfter(now)) {
                long untilMin = Math.max(1, ChronoUnit.MINUTES.between(now, target.startDateTime));
                lblBottomRemainingCaption.setText("시작까지:");
                lblBottomRemainingValue.setText(formatDurationKor(untilMin) + " 후");
                ongoingProgressBar.setValue(0);
                ongoingProgressBar.setString("시작 대기 중 (" + target.startDateTime.format(DateTimeFormatter.ofPattern("HH:mm")) + " 시작)");
            } else {
                lblBottomRemainingCaption.setText("일정 상태:");
                lblBottomRemainingValue.setText("종료됨");
                ongoingProgressBar.setValue(100);
                ongoingProgressBar.setString("완료된 일정입니다.");
            }
        }

        public static String formatDurationKor(long minutes) {
            if (minutes < 60) return minutes + "분";
            long h = minutes / 60;
            long m = minutes % 60;
            return m == 0 ? (h + "시간") : (h + "시간 " + m + "분");
        }
    }

    /**
     * 프로그램 시작점. <code>--verify-headless [출력 폴더]</code> 인자를 주면 창 없이 핵심 함수 검증만 수행한다.
     *
     * @param args 명령행 인자
     */
    public static void main(String[] args) {
        initFontAndLook();

        boolean verifyMode = args.length > 0 && "--verify-headless".equals(args[0]);

        // 데이터 재구축 모드 : --reset-data 인자를 주면 기존 파일을 백업하고 샘플 데이터로 다시 만든 뒤 종료한다.
        if (args.length > 0 && "--reset-data".equals(args[0])) {
            ScheduleRepository resetRepo = new ScheduleRepository();
            Path backup = resetRepo.resetToSampleData();
            System.out.println("[ChronoCircle] 샘플 데이터로 재구축 완료: " + resetRepo.getStoragePath()
                    + " (" + resetRepo.findAll().size() + "건)");
            System.out.println("[ChronoCircle] 기존 데이터 백업: " + (backup != null ? backup : "없음"));
            return;
        }

        // 검증 모드는 실제 데이터 파일을 건드리지 않도록 임시 파일에 샘플 데이터를 만들어 쓴다.
        ScheduleRepository repo;
        if (verifyMode) {
            Path tmp;
            try {
                tmp = Files.createTempFile("chronocircle_verify_", ".ser");
                Files.delete(tmp);
                tmp.toFile().deleteOnExit();
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            repo = new ScheduleRepository(tmp);
            if (System.getProperty("chronocircle.config") == null) {
                // 앱에 저장된 실제 Gemini 키 대신 빈 임시 설정 파일을 쓴다.
                Path cfg = tmp.resolveSibling(tmp.getFileName() + ".properties");
                cfg.toFile().deleteOnExit();
                System.setProperty("chronocircle.config", cfg.toString());
            }
        } else {
            repo = new ScheduleRepository();
            if (AppSettings.isAlignSamplesOnStartup()) {
                repo.alignTodaySamplesToNow(LocalDateTime.now());
            }
        }
        DraftSessionManager draftMgr = new DraftSessionManager();
        AIPromptParser parser = new AIPromptParser();
        // Controller로 저장소, 임시보관함, 파서를 연결
        ScheduleController controller = new ScheduleController(repo, draftMgr, parser);

        // headless 검증 모드 : --verify-headless 인자를 주면 컨트롤러의 핵심 함수들만 호출해 콘솔화면에 출력(간단한 테스트)
        if (verifyMode) {
            String outDir = args.length > 1 ? args[1] : ".";
            runSelfVerificationAndRenderPreviews(controller, outDir);
            return;
        }

        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame(controller);
            frame.setVisible(true);
        });
    }

    // 콘솔 화면 테스트 : 핵심 기능을 실제 날짜 기준으로 호출하고 PASS/FAIL을 출력한다. 하나라도 실패하면 종료 코드 1.
    private static int verifyFailures = 0;

    private static void check(String name, boolean ok, String detail) {
        if (!ok) verifyFailures++;
        System.out.println((ok ? "  [PASS] " : "  [FAIL] ") + name + (detail == null || detail.isEmpty() ? "" : " -> " + detail));
    }

    private static void runSelfVerificationAndRenderPreviews(ScheduleController controller, String outDir) {
        System.out.println("=== [ChronoCircle] 핵심 기능 검증 시작 ===");
        ScheduleRepository repo = controller.getRepository();
        LocalDate today = LocalDate.now();
        LocalDate wf = ScheduleRepository.WIREFRAME_DATE;
        System.out.println("데이터 파일(임시): " + repo.getStoragePath());

        System.out.println("[0] 샘플 데이터");
        check("기준일(" + wf + ") 일과 5건", repo.findByDate(wf).size() == 5, repo.findByDate(wf).size() + "건");
        check("오늘(" + today + ") 일과 5건 이상", repo.findByDate(today).size() >= 5, repo.findByDate(today).size() + "건");
        check("내일 일과 5건 이상", repo.findByDate(today.plusDays(1)).size() >= 5, repo.findByDate(today.plusDays(1)).size() + "건");
        long thisMonth = repo.findAll().stream().filter(s -> YearMonth.from(s.startDateTime).equals(YearMonth.from(today))).count();
        check("이번 달 일정 존재", thisMonth >= 10, thisMonth + "건");
        boolean allValid = repo.findAll().stream().allMatch(s -> s.title != null && !s.title.isEmpty() && s.endDateTime.isAfter(s.startDateTime));
        check("모든 샘플의 제목/시간 유효", allValid, "");

        System.out.println("[1] parseNaturalLanguagePrompt");
        ParsedScheduleDTO p1 = controller.parseNaturalLanguagePrompt("내일 오후 3시 소프트웨어공학 연구실에서 캡스톤 프로젝트 최종 회의");
        check("'내일 오후 3시' -> 내일 15:00", p1.startDateTime != null
                && p1.startDateTime.equals(LocalDateTime.of(today.plusDays(1), LocalTime.of(15, 0))), String.valueOf(p1.startDateTime));
        check("종료 시각이 시작 이후", p1.endDateTime != null && p1.endDateTime.isAfter(p1.startDateTime), String.valueOf(p1.endDateTime));
        check("장소 추출", p1.location != null && p1.location.contains("연구실"), p1.location);
        check("제목 추출", p1.title != null && !p1.title.isEmpty(), p1.title + " | " + p1.parseConfidenceNote);
        ParsedScheduleDTO p2 = controller.parseNaturalLanguagePrompt("12월 3일 오전 10시 30분부터 12시까지 공대 7호관에서 팀 회의");
        check("'12월 3일 10:30~12:00'", p2.startDateTime != null && p2.startDateTime.getMonthValue() == 12
                && p2.startDateTime.getDayOfMonth() == 3 && p2.startDateTime.toLocalTime().equals(LocalTime.of(10, 30))
                && p2.endDateTime != null && p2.endDateTime.toLocalTime().equals(LocalTime.of(12, 0)),
                p2.startDateTime + " ~ " + p2.endDateTime + " | " + p2.location);
        ParsedScheduleDTO p3 = controller.parseNaturalLanguagePrompt("   ");
        check("빈 문장 처리", p3 != null && p3.startDateTime != null, p3 == null ? "null" : p3.parseConfidenceNote);

        AIPromptParser rel = new AIPromptParser();
        LocalDateTime fixedNow = LocalDateTime.of(today, LocalTime.of(7, 30, 10));
        ParsedScheduleDTO p4 = rel.extractScheduleData("지금 시간으로 부터 1분 뒤에 아침밥 먹을거야", today, fixedNow);
        check("'지금부터 1분 뒤' -> 07:31", p4.startDateTime.equals(LocalDateTime.of(today, LocalTime.of(7, 31))), String.valueOf(p4.startDateTime));
        check("구어체 제목 정리", "아침밥 먹기".equals(p4.title), p4.title + " | " + p4.parseConfidenceNote);
        ParsedScheduleDTO p5 = rel.extractScheduleData("1시간 반 후에 도서관에서 공부할 예정", today, fixedNow);
        check("'1시간 반 후' -> 09:00", p5.startDateTime.equals(LocalDateTime.of(today, LocalTime.of(9, 0))), String.valueOf(p5.startDateTime));
        check("상대 시간 + 장소/제목", "도서관".equals(p5.location) && "공부하기".equals(p5.title), p5.location + " / " + p5.title);
        ParsedScheduleDTO p6 = rel.parseKoreanNaturalLanguage("내일 점심 먹기", today, fixedNow);
        check("'점심' -> 12:00", p6.startDateTime.equals(LocalDateTime.of(today.plusDays(1), LocalTime.of(12, 0))), String.valueOf(p6.startDateTime));
        ParsedScheduleDTO p7 = rel.parseKoreanNaturalLanguage("오후 4시 2시간 동안 세미나", today, fixedNow);
        check("'2시간 동안'을 2시로 오인하지 않음", p7.startDateTime.toLocalTime().equals(LocalTime.of(16, 0))
                && p7.endDateTime.toLocalTime().equals(LocalTime.of(18, 0)), p7.startDateTime + " ~ " + p7.endDateTime);
        check("'회의 후'는 상대 시간 아님", AIPromptParser.findRelativeTime("회의 후 식사") == null, "");
        String req = AIPromptParser.buildGeminiRequest("1분 뒤 아침", today, fixedNow, AIPromptParser.thinkingConfigFor(AIPromptParser.DEFAULT_MODEL));
        check("Gemini 요청에 현재 시각과 thinking 최소화 포함", req.contains("07:30") && req.contains("\"thinkingLevel\":\"minimal\""), "");

        System.out.println("[2] saveOrUpdateSchedule / 임시 저장");
        ScheduleDTO draft = new ScheduleDTO(null, "작성 중이던 임시 일정",
                LocalDateTime.of(today, LocalTime.of(17, 0)), LocalDateTime.of(today, LocalTime.of(18, 0)),
                "공대 도서관", "실수로 창을 닫아도 보존되는 메모", true, 30, 0, 2);
        boolean draftOk = controller.saveOrUpdateSchedule(draft, true);
        check("임시 저장 후 복원", draftOk && controller.getDraftManager().hasDraft()
                && "작성 중이던 임시 일정".equals(controller.getDraftManager().getDraft().title), "");
        controller.saveOrUpdateSchedule(new ScheduleDTO(), true);
        check("빈 폼 임시 저장 시 보관본 삭제", !controller.getDraftManager().hasDraft(), "");

        int before = repo.findAll().size();
        ScheduleDTO bad = new ScheduleDTO(null, "  ", LocalDateTime.of(today, LocalTime.of(9, 0)),
                LocalDateTime.of(today, LocalTime.of(10, 0)), "", "", false, 0, 0, 0);
        check("제목 없음 -> 거부", !controller.saveOrUpdateSchedule(bad, false), "");
        ScheduleDTO badTime = new ScheduleDTO(null, "시간 오류", LocalDateTime.of(today, LocalTime.of(10, 0)),
                LocalDateTime.of(today, LocalTime.of(9, 0)), "", "", false, 0, 0, 0);
        check("종료가 시작보다 빠름 -> 거부", !controller.saveOrUpdateSchedule(badTime, false), "");
        ScheduleDTO good = new ScheduleDTO(null, "검증용 회의", LocalDateTime.of(today, LocalTime.of(22, 0)),
                LocalDateTime.of(today, LocalTime.of(23, 0)), "검증실", "자동 검증", true, 10, 5, 1);
        controller.getDraftManager().saveDraft(draft);
        check("정상 일정 저장", controller.saveOrUpdateSchedule(good, false) && repo.findAll().size() == before + 1, "");
        check("정상 저장 후 임시 보관본 삭제", !controller.getDraftManager().hasDraft(), "");
        good.title = "검증용 회의(수정)";
        controller.saveOrUpdateSchedule(good, false);
        check("같은 ID로 수정", repo.findAll().size() == before + 1
                && repo.findById(good.id).map(s -> s.title.equals("검증용 회의(수정)")).orElse(false), "");
        check("파일에 저장됨", new ScheduleRepository(repo.getStoragePath()).findById(good.id).isPresent(), "");

        System.out.println("[3] 시간 겹침 검사");
        List<ScheduleDTO> ov = repo.findOverlapping(LocalDateTime.of(wf, LocalTime.of(12, 0)), LocalDateTime.of(wf, LocalTime.of(14, 0)), null);
        check("기준일 12~14시와 겹치는 일정 2건(특강, 실습)", ov.size() == 2, ov.size() + "건");
        List<ScheduleDTO> ov2 = repo.findOverlapping(LocalDateTime.of(wf, LocalTime.of(9, 30)), LocalDateTime.of(wf, LocalTime.of(11, 0)), null);
        check("경계가 맞닿는 시간대는 겹침 아님", ov2.isEmpty(), ov2.size() + "건");

        System.out.println("[4] calculateCircularSegments");
        List<CircularScheduleSegment> segs = controller.calculateCircularSegments(wf, LocalTime.of(12, 18));
        check("기준일 세그먼트 5개", segs.size() == 5, segs.size() + "개");
        long ongoing = segs.stream().filter(sg -> sg.isOngoing).count();
        boolean ongoingIsLecture = segs.stream().anyMatch(sg -> sg.isOngoing && sg.schedule.title.equals("소프트웨어공학 특강"));
        check("12:18 진행 중 = 소프트웨어공학 특강 1건", ongoing == 1 && ongoingIsLecture, "");
        CircularScheduleSegment first = segs.get(0);
        check("08:30~09:30 각도 (시작 142.5°, 중심각 -15°)", Math.abs(first.rawStartAngleDeg - 142.5) < 0.01
                && Math.abs(first.sweepAngleDeg + 15.0) < 0.01, first.rawStartAngleDeg + ", " + first.sweepAngleDeg);

        System.out.println("[5] checkAndDispatchNotifications");
        int n1 = controller.checkAndDispatchNotifications(LocalDateTime.of(wf, LocalTime.of(10, 30)));
        check("기준일 10:30 알림 1건 (특강 30분 전)", n1 == 1, n1 + "건");
        int n2 = controller.checkAndDispatchNotifications(LocalDateTime.of(wf, LocalTime.of(10, 30, 30)));
        check("같은 알림 중복 발송 안 함", n2 == 0, n2 + "건");
        int n3 = controller.checkAndDispatchNotifications(LocalDateTime.of(wf, LocalTime.of(8, 20)));
        check("알림 끈 일정(모닝 러닝)은 발송 안 함", n3 == 0, n3 + "건");
        int r1 = controller.checkAndDispatchNotifications(LocalDateTime.of(today, LocalTime.of(21, 50)));
        LocalDateTime nextRep = repo.findById(good.id).map(s -> s.nextNotificationTime).orElse(null);
        check("반복 알림 발송 후 다음 알림 +5분", r1 >= 1 && LocalDateTime.of(today, LocalTime.of(21, 55)).equals(nextRep), r1 + "건, 다음 " + nextRep);

        System.out.println("[6] searchSchedulesByKeyword");
        List<ScheduleSummary> sr = controller.searchSchedulesByKeyword("소프트웨어공학", wf.withDayOfMonth(1), wf.withDayOfMonth(wf.lengthOfMonth()));
        check("기준일이 있는 달에서 '소프트웨어공학' 검색", sr.size() >= 2, sr.size() + "건");
        List<ScheduleSummary> sr2 = controller.searchSchedulesByKeyword("해커톤", today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
        check("이번 달 '해커톤' 검색 1건", sr2.size() == 1, sr2.size() + "건");
        check("빈 검색어 -> 빈 결과", controller.searchSchedulesByKeyword(" ", null, null).isEmpty(), "");
        check("대소문자 무시 검색", !controller.searchSchedulesByKeyword("dfs", null, null).isEmpty(), "");

        System.out.println("[7] 삭제");
        check("일정 삭제", repo.deleteById(good.id) && !repo.findById(good.id).isPresent() && repo.findAll().size() == before, "");

        System.out.println("[7-1] 오늘 샘플 일정 현재 시각 기준 재배치");
        ScheduleDTO mine = new ScheduleDTO(null, "내가 만든 일정", LocalDateTime.of(today, LocalTime.of(6, 0)),
                LocalDateTime.of(today, LocalTime.of(7, 0)), "집", "", true, 10, 0, 1);
        repo.upsert(mine);
        int tomorrowBefore = repo.findByDate(today.plusDays(1)).size();
        LocalDateTime noon = LocalDateTime.of(today, LocalTime.of(12, 0, 40));
        int aligned = repo.alignTodaySamplesToNow(noon);
        repo.alignTodaySamplesToNow(noon);
        List<ScheduleDTO> todayList = repo.findByDate(today);
        long samplesToday = todayList.stream().filter(s -> !s.title.equals("내가 만든 일정")).count();
        check("12:00 기준 재배치 5건, 두 번 해도 중복 없음", aligned == 5 && samplesToday == 5, aligned + "건 / 오늘 샘플 " + samplesToday + "건");
        check("직접 만든 일정은 그대로", repo.findById(mine.id).map(s -> s.startDateTime.equals(mine.startDateTime)).orElse(false), "");
        check("내일 일정은 그대로", repo.findByDate(today.plusDays(1)).size() == tomorrowBefore, "");
        boolean lectureOngoing = todayList.stream().anyMatch(s -> s.title.equals("소프트웨어공학 특강") && s.isOngoingAt(noon));
        check("재배치 직후 진행 중 일정 있음(특강)", lectureOngoing, "");
        ScheduleDTO nextTarget = controller.findNextNotificationTarget(noon);
        check("다음 알림 = 실습, 12:02", nextTarget != null && nextTarget.title.equals("데이터베이스 시스템 실습")
                && nextTarget.nextNotificationTime.equals(LocalDateTime.of(today, LocalTime.of(12, 2))),
                nextTarget == null ? "없음" : nextTarget.title + " " + nextTarget.nextNotificationTime);
        int a1 = controller.checkAndDispatchNotifications(LocalDateTime.of(today, LocalTime.of(12, 2, 1)));
        int a2 = controller.checkAndDispatchNotifications(LocalDateTime.of(today, LocalTime.of(12, 2, 30)));
        controller.forgetDispatchedNotification(nextTarget.id, nextTarget.nextNotificationTime);
        int a3 = controller.checkAndDispatchNotifications(LocalDateTime.of(today, LocalTime.of(12, 2, 40)));
        check("알림 발송 -> 중복 차단 -> 기록 삭제 후 다시 발송", a1 == 1 && a2 == 0 && a3 == 1, a1 + "/" + a2 + "/" + a3);
        repo.alignTodaySamplesToNow(LocalDateTime.of(today, LocalTime.of(23, 30)));
        boolean inDay = repo.findByDate(today).stream().allMatch(s -> s.endDateTime.toLocalDate().equals(today));
        check("23:30 재배치 시 모두 오늘 안", inDay, repo.findByDate(today).size() + "건");
        repo.alignTodaySamplesToNow(LocalDateTime.of(today, LocalTime.of(0, 10)));
        boolean startInDay = repo.findByDate(today).stream().allMatch(s -> s.startDateTime.toLocalDate().equals(today));
        check("00:10 재배치 시 모두 오늘 안", startInDay, repo.findByDate(today).size() + "건");
        repo.deleteById(mine.id);

        System.out.println("[8] 설정 파일 (임시): Gemini 키, 시작 옵션");
        check("시작 시 재배치 기본값 켬", AppSettings.isAlignSamplesOnStartup(), "");
        try {
            AppSettings.setBoolean(AppSettings.ALIGN_SAMPLES_ON_STARTUP, false);
            check("시작 시 재배치 끄기 저장", !AppSettings.isAlignSamplesOnStartup(), "");
            AppSettings.setBoolean(AppSettings.ALIGN_SAMPLES_ON_STARTUP, true);
        } catch (IOException ex) {
            check("시작 옵션 저장", false, ex.getMessage());
        }
        check("키 발급 페이지 주소", AIPromptParser.API_KEY_PAGE.startsWith("https://aistudio.google.com/"), AIPromptParser.API_KEY_PAGE);
        try {
            check("처음에는 저장된 키 없음", AIPromptParser.getSavedApiKey() == null, AIPromptParser.configPath().toString());
            AIPromptParser.saveSettings("  TEST-KEY-1234567890  ", "gemini-test-model");
            check("키 저장 후 읽기 (앞뒤 공백 제거)", "TEST-KEY-1234567890".equals(AIPromptParser.getSavedApiKey()), "");
            check("저장한 모델 사용", "gemini-test-model".equals(AIPromptParser.resolveModel()), AIPromptParser.resolveModel());
            boolean propSet = System.getProperty("gemini.api.key") != null;
            check("키 출처 표시", propSet || "앱 설정".equals(AIPromptParser.describeKeySource()), AIPromptParser.describeKeySource());
            check("키 가리기", "TEST…7890".equals(AIPromptParser.maskKey("TEST-KEY-1234567890")), AIPromptParser.maskKey("TEST-KEY-1234567890"));
            AIPromptParser.clearSavedApiKey();
            check("키 삭제 후 모델 설정은 유지", AIPromptParser.getSavedApiKey() == null
                    && "gemini-test-model".equals(AIPromptParser.getSavedModel()), "");
            AIPromptParser.saveSettings(null, null);
            check("키 저장해도 시작 옵션 유지", AppSettings.isAlignSamplesOnStartup(), "");
            check("모델 비우면 기본 모델", System.getenv("GEMINI_MODEL") != null
                    || AIPromptParser.DEFAULT_MODEL.equals(AIPromptParser.resolveModel()), AIPromptParser.resolveModel());
        } catch (IOException ex) {
            check("키 설정 파일 저장", false, ex.getMessage());
        }

        System.out.println("[9] SystemTimer");
        SystemTimer timer = new SystemTimer(null);
        check("시작 시 실제 시각 사용", !timer.isSimulated()
                && Math.abs(Duration.between(LocalDateTime.now(), timer.now()).getSeconds()) < 2, String.valueOf(timer.now()));
        timer.addSimulationMinutes(15);
        check("+15분 시뮬레이션", timer.isSimulated(), String.valueOf(timer.now()));
        timer.resetSimulationOffset();
        check("실제 시각으로 복귀", !timer.isSimulated(), "");

        System.out.println(verifyFailures == 0
                ? "=== [ChronoCircle] 모든 검증 통과 ==="
                : "=== [ChronoCircle] 검증 실패 " + verifyFailures + "건 ===");
        if (verifyFailures > 0) System.exit(1);
    }
}
