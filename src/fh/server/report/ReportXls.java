package fh.server.report;

import fh.common.BusinessException;
import fh.server.dao.ReportDao.AppointmentRow;
import jxl.Workbook;
import jxl.WorkbookSettings;
import jxl.format.Alignment;
import jxl.format.Border;
import jxl.format.BorderLineStyle;
import jxl.format.Colour;
import jxl.format.VerticalAlignment;
import jxl.write.Label;
import jxl.write.WritableCellFormat;
import jxl.write.WritableFont;
import jxl.write.WritableSheet;
import jxl.write.WritableWorkbook;

import java.io.ByteArrayOutputStream;
import java.util.List;

/** 使用 JXL 生成预约记录 XLS 工作簿（保留所有状态，不含身份证号和手机号）。 */
public final class ReportXls {
    private static final String[] HEADERS = {
            "预约号", "就诊日期", "时段", "科室", "医生ID", "医生姓名", "患者ID", "患者姓名", "状态", "创建时间"
    };
    private static final int[] WIDTHS = {16, 14, 14, 16, 12, 14, 14, 14, 10, 22};

    private ReportXls() { }

    public static byte[] write(List<AppointmentRow> rows) throws BusinessException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        WritableWorkbook book = null;
        try {
            WorkbookSettings settings = new WorkbookSettings();
            settings.setSuppressWarnings(true);
            book = Workbook.createWorkbook(out, settings);
            WritableSheet sheet = book.createSheet("预约记录", 0);

            WritableFont headFont = new WritableFont(WritableFont.ARIAL, 10, WritableFont.BOLD);
            WritableCellFormat headFmt = new WritableCellFormat(headFont);
            headFmt.setBackground(Colour.ICE_BLUE);
            headFmt.setAlignment(Alignment.CENTRE);
            headFmt.setVerticalAlignment(VerticalAlignment.CENTRE);
            headFmt.setBorder(Border.ALL, BorderLineStyle.THIN);

            WritableFont bodyFont = new WritableFont(WritableFont.ARIAL, 10, WritableFont.NO_BOLD);
            WritableCellFormat bodyFmt = new WritableCellFormat(bodyFont);
            bodyFmt.setVerticalAlignment(VerticalAlignment.CENTRE);
            bodyFmt.setBorder(Border.ALL, BorderLineStyle.THIN);

            for (int c = 0; c < HEADERS.length; c++) {
                sheet.setColumnView(c, WIDTHS[c]);
                sheet.addCell(new Label(c, 0, HEADERS[c], headFmt));
            }
            for (int i = 0; i < rows.size(); i++) {
                AppointmentRow r = rows.get(i);
                int rowIdx = i + 1;
                sheet.addCell(new Label(0, rowIdx, r.appointmentNumber(), bodyFmt));
                sheet.addCell(new Label(1, rowIdx, r.schedDate, bodyFmt));
                sheet.addCell(new Label(2, rowIdx, r.period, bodyFmt));
                sheet.addCell(new Label(3, rowIdx, r.deptName, bodyFmt));
                sheet.addCell(new Label(4, rowIdx, r.doctorId, bodyFmt));
                sheet.addCell(new Label(5, rowIdx, r.doctorName, bodyFmt));
                sheet.addCell(new Label(6, rowIdx, r.patientId, bodyFmt));
                sheet.addCell(new Label(7, rowIdx, r.patientName, bodyFmt));
                sheet.addCell(new Label(8, rowIdx, r.status, bodyFmt));
                sheet.addCell(new Label(9, rowIdx, r.createTime, bodyFmt));
            }
            book.write();
            book.close();
            book = null;
            return out.toByteArray();
        } catch (Exception e) {
            throw new BusinessException(BusinessException.ERR_SERVER, "生成 XLS 文件失败");
        } finally {
            if (book != null) {
                try {
                    book.close();
                } catch (Exception ignored) { }
            }
        }
    }
}
