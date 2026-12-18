package fh.client.ui.hospital;

import fh.common.Response;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import static fh.client.ui.hospital.HospitalPanel.*;

/** 医院管理端「统计报表」选项卡：预约记录 XLS 导出与月度统计 PDF 生成。 */
final class ReportPanel extends JPanel {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final HospitalPanel app;
    private final JTextField fromField;
    private final JTextField toField;
    private final JComboBox<String> monthBox;
    private final JTable history = table("时间", "报表类型", "统计范围", "处理结果", "保存路径");

    ReportPanel(HospitalPanel app) {
        super(new BorderLayout(0, 10));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(15, 12, 12, 12));

        YearMonth current = YearMonth.now();
        fromField = new JTextField(current.atDay(1).toString(), 10);
        toField = new JTextField(current.atEndOfMonth().toString(), 10);
        fromField.setName("exportFrom");
        toField.setName("exportTo");

        String[] months = new String[24];
        for (int i = 0; i < months.length; i++) {
            months[i] = current.minusMonths(i).toString();
        }
        monthBox = new JComboBox<String>(months);
        monthBox.setEditable(true);
        monthBox.setName("reportMonth");

        JPanel controls = new JPanel(new GridLayout(2, 1, 0, 8));
        JPanel exportCard = card("预约记录导出（Excel .xls）",
                bar(new JLabel("开始日期："), fromField,
                        new JLabel("结束日期："), toField,
                        button("本月", this::fillThisMonth),
                        button("近14天", this::fillNextTwoWeeks),
                        button("导出 XLS", this::exportXls)),
                "按排班就诊日期导出明细（含已预约、已完成、已取消；不含身份证号与手机号）。");

        JPanel pdfCard = card("月度统计报告（PDF）",
                bar(new JLabel("统计月份（yyyy-MM）："), monthBox,
                        button("生成 PDF", this::generatePdf)),
                "按排班所属科室汇总有效预约量与医生工作量（排除已取消预约，保留已停用医生历史记录）。");

        controls.add(exportCard);
        controls.add(pdfCard);

        add(controls, BorderLayout.NORTH);
        add(HospitalPanel.scroll(history), BorderLayout.CENTER);
    }

    private static JPanel card(String title, JPanel row, String tipText) {
        JPanel box = new JPanel(new BorderLayout(0, 2));
        box.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(title),
                BorderFactory.createEmptyBorder(2, 6, 6, 6)));
        box.add(row, BorderLayout.CENTER);
        JLabel tip = new JLabel(tipText);
        tip.setForeground(new Color(96, 112, 124));
        tip.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        box.add(tip, BorderLayout.SOUTH);
        return box;
    }

    private void fillThisMonth() {
        YearMonth ym = YearMonth.now();
        fromField.setText(ym.atDay(1).toString());
        toField.setText(ym.atEndOfMonth().toString());
    }

    private void fillNextTwoWeeks() {
        LocalDate today = LocalDate.now();
        fromField.setText(today.toString());
        toField.setText(today.plusDays(13).toString());
    }

    private void exportXls() {
        String from = fromField.getText().trim();
        String to = toField.getText().trim();
        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("from", from);
        params.put("to", to);
        app.task(() -> app.client.request("APPOINTMENT_EXPORT", params),
                resp -> saveFile(resp, "XLS 预约导出", from + " ~ " + to, "xls", "Excel 97–2003 (*.xls)"));
    }

    private void generatePdf() {
        Object item = monthBox.isEditable() ? monthBox.getEditor().getItem() : monthBox.getSelectedItem();
        String month = item == null ? "" : item.toString().trim();
        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("month", month);
        app.task(() -> app.client.request("MONTHLY_REPORT", params),
                resp -> saveFile(resp, "PDF 月度报告", month, "pdf", "PDF 文档 (*.pdf)"));
    }

    private void saveFile(Response resp, String kind, String scope, String ext, String filterDesc) {
        if (!resp.isOk() || resp.getRecords().isEmpty() || resp.getRecords().get(0).length < 2) {
            JOptionPane.showMessageDialog(this, resp.getMessage(), "未生成文件", JOptionPane.WARNING_MESSAGE);
            app.message(resp.getMessage(), true);
            return;
        }
        String[] rec = resp.getRecords().get(0);
        String defaultName = rec[0];
        byte[] content;
        try {
            content = Base64.getDecoder().decode(rec[1]);
        } catch (IllegalArgumentException e) {
            app.message("返回文件内容解码失败", true);
            return;
        }

        JFileChooser picker = new JFileChooser();
        picker.setFileFilter(new FileNameExtensionFilter(filterDesc, ext));
        picker.setSelectedFile(new File(defaultName));
        if (picker.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            recordHistory(kind, scope, resp.getMessage(), "（已取消保存）");
            app.message("已取消本地保存", false);
            return;
        }
        Path target = picker.getSelectedFile().toPath();
        String suffix = "." + ext;
        if (!target.toString().toLowerCase(Locale.ROOT).endsWith(suffix)) {
            target = Paths.get(target.toString() + suffix);
        }
        if (Files.exists(target)) {
            int choice = JOptionPane.showConfirmDialog(this,
                    "文件已存在，是否覆盖？\n" + target, "确认覆盖", JOptionPane.YES_NO_OPTION);
            if (choice != JOptionPane.YES_OPTION) {
                recordHistory(kind, scope, resp.getMessage(), "（未覆盖已有文件）");
                return;
            }
        }
        try {
            Files.write(target, content);
            recordHistory(kind, scope, resp.getMessage(), target.toString());
            app.message(resp.getMessage() + "，已保存至 " + target, false);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "写入文件失败，请检查目标目录权限", "保存失败", JOptionPane.ERROR_MESSAGE);
            app.message("写入本地文件失败", true);
        }
    }

    private void recordHistory(String kind, String scope, String result, String path) {
        DefaultTableModel model = (DefaultTableModel) history.getModel();
        model.insertRow(0, new Object[]{LocalTime.now().format(TIME_FMT), kind, scope, result, path});
    }
}
