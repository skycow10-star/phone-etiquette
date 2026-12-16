package kr.edu.phonepractice;

/**
 * 상황별 스크립트. 대사는 모든 모드가 같고, 버튼 조작(act)만 전화기 종류마다 다르다.
 * {me} = 내 이름, {dept} = 내 부서 로 바뀐다.
 */
public final class Scripts {
    private Scripts() { }

    public static final String ME = "me", CUST = "cust", MGR = "mgr", ACT = "act", TIP = "tip";

    public static class Line {
        public final String role, text, smart, keyphone, school;
        Line(String role, String text) { this(role, text, null, null, null); }
        Line(String role, String text, String smart, String keyphone, String school) {
            this.role = role; this.text = text; this.smart = smart; this.keyphone = keyphone; this.school = school;
        }
        /** mode: smart | keyphone | school */
        public String actFor(String mode) {
            if ("school".equals(mode)) return school != null ? school : text;
            if ("keyphone".equals(mode)) return keyphone != null ? keyphone : text;
            return smart != null ? smart : text;
        }
    }

    public static class Situation {
        public final String title, desc, other;
        public final Line[] lines;
        Situation(String title, String desc, String other, Line... lines) {
            this.title = title; this.desc = desc; this.other = other; this.lines = lines;
        }
    }

    private static Line me(String t) { return new Line(ME, t); }
    private static Line cust(String t) { return new Line(CUST, t); }
    private static Line mgr(String t) { return new Line(MGR, t); }
    private static Line tip(String t) { return new Line(TIP, t); }
    private static Line act(String smart, String keyphone, String school) { return new Line(ACT, "", smart, keyphone, school); }

    public static final Situation[] ALL = {
        new Situation("전화 받기", "첫인사, 용건 듣기", "고객 (한빛상사 김민수)",
            act("[받기]를 누르세요.", "수화기를 드세요.", "수화기를 드세요."),
            me("감사합니다. {dept} {me}입니다."),
            cust("안녕하세요, 한빛상사 김민수입니다. 지난주에 보낸 견적서 때문에 전화드렸어요."),
            me("네, 한빛상사 김민수 님. 견적서 건 말씀이시죠? 어떤 점이 궁금하신가요?"),
            cust("금액이 처음 안내받은 것과 조금 달라서요."),
            me("금액이 처음 안내와 다르다는 말씀이시군요. 확인해서 오늘 안으로 연락드려도 될까요?"),
            tip("용건은 받아 적고, 한 번 더 말해서(복창) 확인해요."),
            cust("네, 그렇게 해 주세요."),
            me("감사합니다. 연락처를 여쭤봐도 될까요?"),
            cust("010-1234-5678입니다."),
            me("010-1234-5678, 확인했습니다. 감사합니다. 안녕히 계십시오."),
            tip("상대가 먼저 끊을 때까지 기다렸다가 끊어요.")),
        new Situation("전화 걸기", "자기소개, 통화 가능 여부", "인사부 담당자",
            act("번호를 누르고 초록 버튼", "수화기를 들고 내선번호 + #", "수화기를 들고 내선번호"),
            cust("네, 인사부 박도현입니다."),
            me("안녕하세요. {dept} {me}입니다. 지금 잠시 통화 괜찮으십니까?"),
            cust("네, 말씀하세요."),
            me("연차 신청 방법을 여쭤보려고 전화드렸습니다."),
            cust("사내 시스템에서 신청하시고 팀장님 결재를 받으시면 돼요."),
            me("사내 시스템에서 신청하고 팀장님 결재를 받으면 되는군요. 친절하게 알려 주셔서 감사합니다."),
            tip("건 사람이 먼저 인사하고 끊어요."),
            me("안녕히 계십시오.")),
        new Situation("돌려주기", "담당자에게 연결하기", "고객 (한빛상사 김민수)",
            me("감사합니다. {dept} {me}입니다."),
            cust("견적서 건으로 총무부 최수아 씨 부탁드립니다."),
            me("네, 총무부 최수아 씨께 연결해 드리겠습니다. 잠시만 기다려 주시겠습니까?"),
            act("[돌려주기] → 201 입력 → [먼저 알리고 넘기기]", "[돌려주기] → 2 0 1 # (고객은 대기음)", "[플래시] → 2 0 1 (고객은 대기음)"),
            mgr("네, 총무부 최수아입니다."),
            me("한빛상사 김민수 과장님께서 견적서 건으로 전화하셨습니다. 연결해 드리겠습니다."),
            act("[넘겨주기 완료]", "수화기 내려놓기 → 연결됨", "수화기 내려놓기 → 연결됨"),
            tip("담당자가 안 받으면 고객에게 돌아가서 메모를 받아요."),
            act("[고객에게 돌아가기]", "[보류] → 고객과 다시 통화", "[플래시] → 고객과 다시 통화"),
            me("기다려 주셔서 감사합니다. 지금 최수아 씨가 자리에 안 계신데, 메모 남겨 드릴까요?")),
        new Situation("당겨받기", "동료 자리 전화 대신 받기", "고객 (한빛상사 김민수)",
            tip("같은 부서 동료 전화가 울리는데 동료가 자리에 없어요."),
            act("[당겨받기]", "수화기 들고 [당겨받기]", "수화기 들고 #"),
            me("감사합니다. {dept} {me}입니다. 이준호 씨 자리 전화 대신 받았습니다."),
            cust("이준호 씨 안 계신가요?"),
            me("지금 잠시 자리를 비우셨습니다. 메모 남겨 드릴까요?"),
            cust("네, 한빛상사 김민수가 전화했다고 전해 주세요."),
            me("한빛상사 김민수 님이시죠. 연락처를 여쭤봐도 될까요?"),
            tip("통화가 끝나면 [메모 작성]으로 이준호 씨에게 전언 메모를 보내요.")),
        new Situation("부재 시 메모", "전언 메모 받기", "고객 (대한물산 이서연)",
            me("감사합니다. {dept} {me}입니다."),
            cust("정다은 씨 부탁드립니다."),
            me("죄송합니다만, 정다은 씨는 지금 회의 중이십니다. 메모 남겨 드릴까요?"),
            cust("네, 대한물산 이서연인데요, 납품 일정 때문에 전화 부탁드린다고 전해 주세요."),
            me("대한물산 이서연 님, 납품 일정 건으로 전화 요청하신다는 말씀이시죠. 연락처를 알려 주시겠습니까?"),
            cust("02-555-1234입니다."),
            me("02-555-1234. 회의 끝나시면 바로 전해 드리겠습니다. 저는 {dept} {me}였습니다."),
            tip("메모 필수 항목: 누구에게 · 누가 · 연락처 · 용건 · 회신 여부 · 받은 시각 · 받은 사람")),
        new Situation("보류하기", "기다리게 할 때", "고객 (한빛상사 김민수)",
            cust("지난달 주문 건 배송이 언제 되나요?"),
            me("확인해 드리겠습니다. 잠시만 기다려 주시겠습니까?"),
            act("[보류]", "[보류]", "[플래시]"),
            tip("30초가 넘으면 중간에 한 번 돌아와 안내해요."),
            act("[보류 해제]", "[보류] 한 번 더", "[플래시] 한 번 더"),
            me("기다려 주셔서 감사합니다. 확인해 보니 내일 오전에 출고됩니다."),
            tip("오래 걸릴 것 같으면 \"확인 후 다시 연락드려도 될까요?\" 하고 끊어요.")),
        new Situation("잘못 걸린 전화", "정중하게 안내하기", "고객",
            me("감사합니다. {dept} {me}입니다."),
            cust("거기 인사부 아닌가요?"),
            me("여기는 {dept}입니다. 인사부로 연결해 드릴까요?"),
            cust("네, 부탁드려요."),
            me("인사부로 연결해 드리겠습니다. 잠시만 기다려 주시겠습니까?"),
            act("[돌려주기] → 인사부 번호", "[돌려주기] → 내선 + # → 내려놓기", "[플래시] → 내선 → 내려놓기"),
            tip("\"잘못 거셨어요\" 하고 끊지 말고, 알맞은 곳으로 안내해요.")),
        new Situation("항의 전화", "화난 고객 응대", "고객 (화가 난 고객)",
            cust("주문한 물건이 일주일째 안 오잖아요! 어떻게 된 거예요?"),
            me("많이 기다리셨죠. 불편을 드려 정말 죄송합니다."),
            tip("먼저 공감하고 사과해요. 말을 끊거나 변명하지 않아요."),
            me("주문하신 분 성함과 주문 번호를 알려 주시면 바로 확인해 드리겠습니다."),
            cust("박지훈이고요, 주문 번호는 2026-1234요."),
            me("박지훈 님, 주문 번호 2026-1234 확인하겠습니다. 잠시만 기다려 주시겠습니까?"),
            me("기다려 주셔서 감사합니다. 배송이 지연되었습니다. 오늘 안으로 출고되도록 하고, 담당자가 다시 연락드리겠습니다."),
            tip("해결 방법과 다음 연락을 약속하고, 끝까지 정중하게 마무리해요.")),
        new Situation("통화 마무리", "복창, 끊는 순서", "고객 (한빛상사 김민수)",
            me("말씀하신 내용 다시 확인하겠습니다. 견적서 수정본을 내일까지 메일로 보내 드리면 되는 거죠?"),
            cust("네, 맞아요."),
            me("네, 내일 오전까지 보내 드리겠습니다. 다른 궁금하신 점은 없으십니까?"),
            cust("없어요. 감사합니다."),
            me("감사합니다. 좋은 하루 보내십시오."),
            tip("건 쪽이 먼저 끊는 게 원칙이에요. 고객·윗사람보다 늦게, 수화기는 살며시 내려놓아요."),
            act("[끊기]", "상대가 끊은 뒤 수화기 내려놓기", "상대가 끊은 뒤 수화기 내려놓기")),
        new Situation("안내 데스크", "대표번호로 걸려 온 전화", "외부 고객",
            me("감사합니다. ○○상사입니다."),
            cust("견적 문의를 하려고 하는데요."),
            me("견적 문의시군요. 영업부로 연결해 드리겠습니다. 잠시만 기다려 주시겠습니까?"),
            act("부서 버튼 [영업부]", "[돌려주기] → 영업부 번호", "[플래시] → 영업부 번호"),
            tip("대표번호는 회사 이름으로 받아요. 용건을 듣고 알맞은 부서로 연결해요.")),
    };

    public static String fill(String t, String name, String dept) {
        return t.replace("{me}", name == null ? "" : name).replace("{dept}", dept == null ? "" : dept);
    }
}
