package fh.server.report;

import fh.common.BusinessException;
import fh.common.Protocol;
import fh.common.Response;
import fh.common.entity.Schedule;
import fh.server.dao.ReportDao;
import fh.server.dao.ReportDao.AppointmentRow;
import fh.server.dao.ReportDao.Summary;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** 统计与导出业务：校验日期范围、调用报表 DAO 生成文件并校验 12 MiB 协议帧体积。 */
public final class ReportService {
    public static final int MAX_FRAME_BYTES = 12 * 1024 * 1024;
    static final int MAX_XLS_ROWS = 65535;
    static final int MAX_EXPORT_DAYS = 366;

    private final ReportDao dao;
    private final int maxFrameBytes;

    public ReportService(ReportDao dao) {
        this(dao, MAX_FRAME_BYTES);
    }

    public ReportService(ReportDao dao, int maxFrameBytes) {
        this.dao = dao;
        this.maxFrameBytes = maxFrameBytes;
    }

    public boolean handles(String command) {
        return "VISIT_LIST".equals(command) || "APPOINTMENT_EXPORT".equals(command) || "MONTHLY_REPORT".equals(command);
    }

    public Response execute(String command, Map<String, String> fields) throws Exception {
        if ("VISIT_LIST".equals(command)) {
            LocalDate day = parseDate(fields.get("date"), "就诊日期");
            Response result = Response.ok();
            for (AppointmentRow a : dao.appointments(day, day.plusDays(1), 10001)) {
                if (result.getRecords().size() == 10000) throw new BusinessException(400, "单日记录过多，请导出 XLS");
                result.addRecord(a.appointmentNumber(), a.period, a.deptName, a.doctorName,
                        a.patientId, a.patientName, a.status);
            }
            return result;
        }
        if ("APPOINTMENT_EXPORT".equals(command)) {
            return exportAppointments(fields);
        }
        if ("MONTHLY_REPORT".equals(command)) {
            return monthlyReport(fields);
        }
        throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "未知报表命令");
    }

    private Response exportAppointments(Map<String, String> fields) throws Exception {
        LocalDate from = parseDate(fields == null ? null : fields.get("from"), "开始日期");
        LocalDate to = parseDate(fields == null ? null : fields.get("to"), "结束日期");
        if (from.isAfter(to)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "开始日期不能晚于结束日期");
        }
        long span = ChronoUnit.DAYS.between(from, to) + 1;
        if (span > MAX_EXPORT_DAYS) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "单次导出跨度不能超过 366 天");
        }
        List<AppointmentRow> rows = dao.appointments(from, to.plusDays(1), MAX_XLS_ROWS + 1);
        if (rows.size() > MAX_XLS_ROWS) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "导出记录超过 XLS 单表上限（65535条），请缩小日期范围");
        }
        byte[] xls;
        try {
            xls = ReportXls.write(rows);
        } catch (LinkageError e) {
            throw new BusinessException(BusinessException.ERR_SERVER, "服务端缺少 JXL 依赖，请检查 lib 目录");
        }
        String fileName = "预约记录_" + from + "_" + to + ".xls";
        return buildFileResponse("已导出 " + rows.size() + " 条预约记录", fileName, xls);
    }

    private Response monthlyReport(Map<String, String> fields) throws Exception {
        YearMonth ym = parseMonth(fields == null ? null : fields.get("month"));
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.plusMonths(1).atDay(1);
        Summary summary = dao.summary(start, end);
        byte[] pdf;
        try {
            pdf = ReportPdf.write(ym, summary);
        } catch (LinkageError e) {
            throw new BusinessException(BusinessException.ERR_SERVER, "服务端缺少 OpenPDF 依赖，请检查 lib 目录");
        }
        String fileName = "月度统计_" + ym + ".pdf";
        return buildFileResponse("已生成 " + ym + " 月度统计报告", fileName, pdf);
    }

    private Response buildFileResponse(String message, String fileName, byte[] content) throws BusinessException {
        Response resp = Response.ok(message);
        resp.addRecord(fileName, Base64.getEncoder().encodeToString(content));
        if (Protocol.encodeResponse(resp).length > maxFrameBytes) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "生成文件超出传输帧上限，请缩小统计或导出范围");
        }
        return resp;
    }

    private static LocalDate parseDate(String raw, String label) throws BusinessException {
        String s = raw == null ? "" : raw.trim();
        if (!s.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, label + "格式须为 yyyy-MM-dd");
        }
        try {
            LocalDate d = LocalDate.parse(s);
            if (!Schedule.supportsYear(d.getYear())) {
                throw new BusinessException(BusinessException.ERR_BAD_REQUEST, label + "超出可用范围（" + Schedule.FIRST_YEAR + " 至 " + Schedule.LAST_YEAR + " 年）");
            }
            return d;
        } catch (DateTimeException e) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, label + "不是有效的日历日期");
        }
    }

    private static YearMonth parseMonth(String raw) throws BusinessException {
        String s = raw == null ? "" : raw.trim();
        if (!s.matches("\\d{4}-\\d{2}")) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "统计月份格式须为 yyyy-MM");
        }
        try {
            YearMonth ym = YearMonth.parse(s);
            if (!Schedule.supportsYear(ym.getYear())) {
                throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "统计月份超出可用范围（" + Schedule.FIRST_YEAR + "-01 至 " + Schedule.LAST_YEAR + "-12）");
            }
            return ym;
        } catch (DateTimeException e) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "统计月份不是有效的年月");
        }
    }
}
