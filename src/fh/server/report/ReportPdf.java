package fh.server.report;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import fh.common.BusinessException;
import fh.server.dao.ReportDao.DeptStat;
import fh.server.dao.ReportDao.DoctorStat;
import fh.server.dao.ReportDao.Summary;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** 使用 OpenPDF 生成月度统计 PDF，支持 Linux/鲲鹏、macOS、Windows 中文字体加载与子集嵌入。 */
public final class ReportPdf {
    private static final Color INK = new Color(23, 59, 85);
    private static final Color HEADER_BG = new Color(224, 237, 241);
    private static final Color BORDER_COLOR = new Color(196, 210, 218);
    private static final Color MUTED = new Color(96, 112, 124);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String[] SYSTEM_FONTS = {
            "/usr/share/fonts/wqy-microhei/wqy-microhei.ttc",
            "/usr/share/fonts/truetype/wqy/wqy-microhei.ttc",
            "/usr/share/fonts/wenquanyi/wqy-microhei/wqy-microhei.ttc",
            "/usr/share/fonts/wqy-zenhei/wqy-zenhei.ttc",
            "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
            "/usr/share/fonts/wenquanyi/wqy-zenhei/wqy-zenhei.ttc",
            "/usr/share/fonts/google-noto-cjk/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf",
            "/Library/Fonts/Arial Unicode.ttf",
            "/System/Library/Fonts/Supplemental/Arial Unicode.ttf",
            "/System/Library/Fonts/Hiragino Sans GB.ttc",
            "/System/Library/Fonts/PingFang.ttc",
            "/System/Library/Fonts/STHeiti Light.ttc",
            "/System/Library/Fonts/Supplemental/Songti.ttc",
            "C:/Windows/Fonts/msyh.ttc",
            "C:/Windows/Fonts/msyh.ttf",
            "C:/Windows/Fonts/simhei.ttf",
            "C:/Windows/Fonts/simsun.ttc"
    };

    private ReportPdf() { }

    public static byte[] write(YearMonth month, Summary summary) throws BusinessException {
        BaseFont base = loadChineseFont();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 36, 36, 38, 38);
        try {
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = new Font(base, 16f, Font.BOLD, INK);
            Font sectionFont = new Font(base, 12f, Font.BOLD, INK);
            Font headFont = new Font(base, 9.5f, Font.BOLD, INK);
            Font bodyFont = new Font(base, 9.5f, Font.NORMAL, Color.BLACK);
            Font mutedFont = new Font(base, 8.5f, Font.NORMAL, MUTED);

            Paragraph title = new Paragraph(
                    "飞马星球医院 " + month.getYear() + " 年 " + month.getMonthValue() + " 月预约统计报告", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(6f);
            doc.add(title);

            String now = ZonedDateTime.now(ZoneId.of("Asia/Shanghai")).format(TS_FMT);
            Paragraph meta = new Paragraph("统计月份：" + month + "    生成时间：" + now, mutedFont);
            meta.setAlignment(Element.ALIGN_CENTER);
            meta.setSpacingAfter(14f);
            doc.add(meta);

            int totalValid = summary.valid();
            int totalDone = summary.done();
            int totalBooked = totalValid - totalDone;
            Paragraph overview = new Paragraph(
                    "月度概览：有效预约共 " + totalValid + " 人次（待就诊/已预约 " + totalBooked
                    + "，已完成 " + totalDone + "）；另有已取消预约 " + summary.cancelled + " 人次（不计入有效统计）。",
                    bodyFont);
            overview.setSpacingAfter(12f);
            doc.add(overview);

            Paragraph sec1 = new Paragraph("一、各科室预约量统计", sectionFont);
            sec1.setSpacingAfter(6f);
            doc.add(sec1);

            PdfPTable deptTable = new PdfPTable(new float[]{1.0f, 2.6f, 1.4f, 1.4f});
            deptTable.setWidthPercentage(100f);
            deptTable.setSpacingAfter(14f);
            addHeader(deptTable, headFont, "科室编号", "科室名称", "有效预约量", "占比");
            for (DeptStat d : summary.departments) {
                String ratio = totalValid == 0 ? "0.0%"
                        : String.format(Locale.ROOT, "%.1f%%", d.valid * 100.0 / totalValid);
                addCell(deptTable, String.valueOf(d.deptId), bodyFont, Element.ALIGN_CENTER);
                addCell(deptTable, d.deptName, bodyFont, Element.ALIGN_LEFT);
                addCell(deptTable, String.valueOf(d.valid), bodyFont, Element.ALIGN_RIGHT);
                addCell(deptTable, ratio, bodyFont, Element.ALIGN_RIGHT);
            }
            addCell(deptTable, "合计", headFont, Element.ALIGN_CENTER);
            addCell(deptTable, "全部科室（共 " + summary.departments.size() + " 个）", headFont, Element.ALIGN_LEFT);
            addCell(deptTable, String.valueOf(totalValid), headFont, Element.ALIGN_RIGHT);
            addCell(deptTable, totalValid == 0 ? "0.0%" : "100.0%", headFont, Element.ALIGN_RIGHT);
            doc.add(deptTable);

            Paragraph sec2 = new Paragraph("二、医生工作量统计", sectionFont);
            sec2.setSpacingAfter(6f);
            doc.add(sec2);

            PdfPTable docTable = new PdfPTable(new float[]{1.3f, 1.2f, 1.6f, 1.3f, 1.0f, 1.1f, 1.1f, 1.0f});
            docTable.setWidthPercentage(100f);
            docTable.setSpacingAfter(12f);
            addHeader(docTable, headFont, "医生ID", "姓名", "所属科室", "职称", "状态", "排班时段", "有效预约", "已完成");
            for (DoctorStat d : summary.doctors) {
                addCell(docTable, d.doctorId, bodyFont, Element.ALIGN_CENTER);
                addCell(docTable, d.name, bodyFont, Element.ALIGN_LEFT);
                addCell(docTable, d.deptName, bodyFont, Element.ALIGN_LEFT);
                addCell(docTable, d.title.isEmpty() ? "-" : d.title, bodyFont, Element.ALIGN_LEFT);
                addCell(docTable, d.active ? "在职" : "已停用", bodyFont, Element.ALIGN_CENTER);
                addCell(docTable, String.valueOf(d.slots), bodyFont, Element.ALIGN_RIGHT);
                addCell(docTable, String.valueOf(d.valid), bodyFont, Element.ALIGN_RIGHT);
                addCell(docTable, String.valueOf(d.done), bodyFont, Element.ALIGN_RIGHT);
            }
            doc.add(docTable);

            Paragraph note = new Paragraph(
                    "口径说明：按排班就诊日期（schedule.sched_date）归属月份，科室按排班所属科室（schedule.dept_id）汇总；"
                    + "有效预约排除“已取消”记录，历史统计保留已停用医生。",
                    mutedFont);
            doc.add(note);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new BusinessException(BusinessException.ERR_SERVER, "生成月度 PDF 报告失败");
        } finally {
            if (doc.isOpen()) {
                try {
                    doc.close();
                } catch (Exception ignored) { }
            }
        }
    }

    public static boolean hasChineseFont() {
        try {
            loadChineseFont();
            return true;
        } catch (BusinessException e) {
            return false;
        }
    }

    static BaseFont loadChineseFont() throws BusinessException {
        String configured = System.getProperty("feima.pdf.font");
        if (configured == null || configured.trim().isEmpty()) {
            configured = System.getenv("FEIMA_PDF_FONT");
        }
        if (configured != null && !configured.trim().isEmpty()) {
            BaseFont bf = tryCreateFont(configured.trim());
            if (bf == null) {
                throw new BusinessException(BusinessException.ERR_SERVER,
                        "指定的中文字体不可用，请检查 FEIMA_PDF_FONT 配置");
            }
            return bf;
        }
        Path fontsDir = Paths.get("fonts");
        if (Files.isDirectory(fontsDir)) {
            List<String> localFonts = new ArrayList<String>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(fontsDir)) {
                for (Path p : stream) {
                    String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (Files.isRegularFile(p) && (name.endsWith(".ttf") || name.endsWith(".ttc") || name.endsWith(".otf"))) {
                        localFonts.add(p.toString());
                    }
                }
            } catch (Exception ignored) { }
            Collections.sort(localFonts);
            for (String candidate : localFonts) {
                BaseFont bf = tryCreateFont(candidate);
                if (bf != null) return bf;
            }
        }
        for (String candidate : SYSTEM_FONTS) {
            BaseFont bf = tryCreateFont(candidate);
            if (bf != null) return bf;
        }
        throw new BusinessException(BusinessException.ERR_SERVER,
                "服务端未找到中文字体，请安装文泉驿/Noto CJK 字体或设置 FEIMA_PDF_FONT");
    }

    private static BaseFont tryCreateFont(String raw) {
        String filePart = raw;
        String spec = raw;
        int comma = raw.lastIndexOf(',');
        if (comma > 0 && raw.substring(comma + 1).matches("\\d+")) {
            filePart = raw.substring(0, comma);
        } else if (raw.toLowerCase(Locale.ROOT).endsWith(".ttc")) {
            spec = raw + ",0";
        }
        try {
            if (!Files.isRegularFile(Paths.get(filePart))) return null;
            BaseFont bf = BaseFont.createFont(spec, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            if (!bf.charExists('医') || !bf.charExists('院')) return null;
            bf.setSubset(true);
            return bf;
        } catch (Exception e) {
            return null;
        }
    }

    private static void addHeader(PdfPTable table, Font font, String... labels) {
        for (String label : labels) {
            PdfPCell cell = new PdfPCell(new Phrase(label, font));
            cell.setBackgroundColor(HEADER_BG);
            cell.setBorderColor(BORDER_COLOR);
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cell.setPadding(6f);
            table.addCell(cell);
        }
        table.setHeaderRows(1);
    }

    private static void addCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font));
        cell.setBorderColor(BORDER_COLOR);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(5f);
        table.addCell(cell);
    }
}
