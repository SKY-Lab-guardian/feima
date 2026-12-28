package fh.common;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 字段校验工具，对应业务规则 R1~R8。
 * 客户端与服务端共用，保证两端校验口径一致。
 * 提供三类能力：
 *   1) check*  布尔校验（供两端内部判断）
 *   2) validate* 返回短原因字符串（供 R 系列规则用例）
 *   3) 脱敏 / 年龄推算 / 校验位等工具方法
 */
public final class Validator {

    private static final int[] ID_WEIGHTS = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
    private static final char[] ID_CHECK = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

    private Validator() {
    }

    // ================= 布尔校验 =================

    /** R1 患者 ID：10 位数字。 */
    public static boolean checkPatientId(String id) {
        return id != null && id.matches("\\d{10}");
    }

    /** R2 医生 ID：8 位数字。 */
    public static boolean checkDoctorId(String id) {
        return id != null && id.matches("\\d{8}");
    }

    /** R3 身份证：18 位数字，校验位与出生日期合法。 */
    public static boolean checkIdCard(String idCard) {
        return validateIdCard(idCard) == null;
    }

    /** R4 手机号格式。 */
    public static boolean checkPhone(String phone) {
        return phone != null && phone.matches("1[3-9]\\d{9}");
    }

    /** R5 性别 M/F（支持男/女归一化）。 */
    public static boolean checkGender(String gender) {
        String g = normalizeGender(gender);
        return "M".equals(g) || "F".equals(g);
    }

    /** R6 密码不少于 4 位且不含空格。 */
    public static boolean checkPassword(String pwd) {
        return validatePassword(pwd) == null;
    }

    /** R7 姓名 1~20 字符且不含数字。 */
    public static boolean checkName(String name) {
        return validateName(name) == null;
    }

    /** R8 年满 10 岁。 */
    public static boolean checkAge(String idCard) {
        return ageOf(idCard) >= 10;
    }

    // ================= 校验位 / 出生 / 年龄 =================

    /** 计算身份证前 17 位对应的正确校验位（大写）；非法返回空格。 */
    public static char idCardCheckDigit(String idCard) {
        if (idCard == null || idCard.length() < 17) {
            return ' ';
        }
        int sum = 0;
        for (int i = 0; i < 17; i++) {
            char c = idCard.charAt(i);
            if (c < '0' || c > '9') {
                return ' ';
            }
            sum += (c - '0') * ID_WEIGHTS[i];
        }
        return ID_CHECK[sum % 11];
    }

    /** 由身份证推导出生日期（yyyy-MM-dd）；非法返回 null。 */
    public static String birthdayOf(String idCard) {
        if (idCard == null || idCard.length() < 14) {
            return null;
        }
        String ymd = idCard.substring(6, 14);
        if (!isValidBirth(ymd)) {
            return null;
        }
        return ymd.substring(0, 4) + "-" + ymd.substring(4, 6) + "-" + ymd.substring(6, 8);
    }

    /** 由身份证推算周岁年龄；身份证非法返回 -1。 */
    public static int ageOf(String idCard) {
        String birth = birthdayOf(idCard);
        if (birth == null) {
            return -1;
        }
        LocalDate bd = LocalDate.parse(birth);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        int age = today.getYear() - bd.getYear();
        if (today.getMonthValue() < bd.getMonthValue()
                || (today.getMonthValue() == bd.getMonthValue()
                    && today.getDayOfMonth() < bd.getDayOfMonth())) {
            age--;
        }
        return age;
    }

    private static boolean isValidBirth(String ymd) {
        try {
            return LocalDate.parse(ymd, DateTimeFormatter.BASIC_ISO_DATE).getYear() > 0;
        } catch (Exception e) {
            return false;
        }
    }

    // ================= 归一化 / 脱敏 =================

    /** 归一化性别：M/F/m/f/男/女 → M/F；无法识别返回原串（trim 后）。 */
    public static String normalizeGender(String gender) {
        if (gender == null) {
            return null;
        }
        String g = gender.trim();
        if (g.equalsIgnoreCase("M") || g.equals("男") || g.equalsIgnoreCase("male")) {
            return "M";
        }
        if (g.equalsIgnoreCase("F") || g.equals("女") || g.equalsIgnoreCase("female")) {
            return "F";
        }
        return g;
    }

    /** 手机号脱敏：13800138000 → 138****8000。 */
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() != 11) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }

    /** 身份证脱敏：前 6 位 + 8 个 * + 后 4 位。 */
    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() != 18) {
            return idCard;
        }
        return idCard.substring(0, 6) + "********" + idCard.substring(14);
    }

    // ================= 短原因（R 系列规则用例）=================

    /** 患者 ID 校验原因；通过返回 null。 */
    public static String validatePatientId(String id) {
        if (id == null || id.trim().isEmpty()) {
            return "不能为空";
        }
        if (!id.matches("\\d{10}")) {
            return "必须是 10 位数字";
        }
        return null;
    }

    /** 医生 ID 校验原因；通过返回 null。 */
    public static String validateDoctorId(String id) {
        if (id == null || id.trim().isEmpty()) {
            return "不能为空";
        }
        if (!id.matches("\\d{8}")) {
            return "必须是 8 位数字";
        }
        return null;
    }

    /** 身份证校验原因；通过返回 null。 */
    public static String validateIdCard(String idCard) {
        if (idCard == null || idCard.trim().isEmpty()) {
            return "不能为空";
        }
        if (!idCard.matches("\\d{18}")) {
            if (idCard.length() != 18) {
                return "必须是 18 位数字";
            }
            return "必须全为数字，不能含 X 或其他字符";
        }
        if (!isValidBirth(idCard.substring(6, 14))) {
            return "出生日期不合法";
        }
        char expect = idCardCheckDigit(idCard);
        if (expect == ' ' || Character.toUpperCase(idCard.charAt(17)) != expect) {
            return "校验位不正确";
        }
        return null;
    }

    /** 手机号校验原因；通过返回 null。 */
    public static String validatePhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return "不能为空";
        }
        if (!phone.matches("1[3-9]\\d{9}")) {
            return "格式不正确";
        }
        return null;
    }

    /** 性别校验原因；通过返回 null。 */
    public static String validateGender(String gender) {
        if (gender == null || gender.trim().isEmpty()) {
            return "不能为空";
        }
        String n = normalizeGender(gender);
        if (!"M".equals(n) && !"F".equals(n)) {
            return "只能填 M 或 F";
        }
        return null;
    }

    /** 密码校验原因；通过返回 null。 */
    public static String validatePassword(String pwd) {
        if (pwd == null || pwd.isEmpty()) {
            return "不能为空";
        }
        int length = pwd.codePointCount(0, pwd.length());
        if (length > 128) return "不能多于 128 位";
        if (pwd.codePoints().anyMatch(Validator::isSpace)) return "不能包含空白字符";
        if (length < 4) {
            return "不能少于 4 位";
        }
        return null;
    }

    /** 姓名校验原因；通过返回 null。 */
    public static String validateName(String name) {
        if (name == null || name.codePoints().allMatch(Validator::isSpace)) return "不能为空";
        String n = name.trim();
        if (n.codePointCount(0, n.length()) > 20) return "不能超过 20 个字符";
        if (n.codePoints().anyMatch(Character::isDigit)) return "不能包含数字";
        return null;
    }

    private static boolean isSpace(int ch) {
        return Character.isWhitespace(ch) || Character.isSpaceChar(ch);
    }

    /** 注册窗口与服务端返回相同的首个错误，唯一性仍由服务端判断。 */
    public static String registrationError(String id, String name, String pwd, String idCard,
                                           String phone, String gender) {
        if (!checkPatientId(id)) return "患者ID必须为10位数字";
        String reason = validateName(name);
        if (reason != null) return "姓名" + reason;
        reason = validatePassword(pwd);
        if (reason != null) return "密码" + reason;
        reason = validateIdCard(idCard);
        if (reason != null) return "身份证号：" + reason;
        if (!checkAge(idCard)) return "患者须年满10岁";
        if (!checkPhone(phone)) return "手机号须为11位数字，以13至19开头";
        if (!"M".equals(gender) && !"F".equals(gender)) return "性别须为M或F";
        return null;
    }

    /** 年龄校验原因；通过返回 null。 */
    public static String validateAge(String idCard) {
        if (ageOf(idCard) < 10) {
            return "未满 10 周岁";
        }
        return null;
    }
}