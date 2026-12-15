package fh.client.ui.hospital;

import fh.common.Response;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.nio.file.*;
import java.util.*;
import static fh.client.ui.hospital.HospitalPanel.*;

final class ImportPanel extends JPanel {
    private final HospitalPanel app;
    private final JLabel file = new JLabel("请选择 Excel 97–2003 工作簿（.xls）");
    private final JLabel summary = new JLabel("预览不会写入数据库。请核对后再确认导入。");
    private final JTable table = table("工作表", "行号", "医生 ID", "姓名", "科室 / 日期", "职称 / 时段", "专长 / 号源");
    private final JButton confirm = button("确认导入", this::submit);
    private String content;

    ImportPanel(HospitalPanel app) {
        super(new BorderLayout(0, 8));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(15, 12, 12, 12));
        confirm.setName("confirmImport");
        confirm.setEnabled(false);
        add(bar(button("选择 XLS 并预览", this::choose), button("保存空白模板", this::saveTemplate), file), BorderLayout.NORTH);
        add(HospitalPanel.scroll(table), BorderLayout.CENTER);
        add(bar(confirm, summary), BorderLayout.SOUTH);
    }

    private void saveTemplate() {
        JFileChooser picker = new JFileChooser();
        picker.setSelectedFile(new java.io.File("医院导入模板.xls"));
        if (picker.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path file = picker.getSelectedFile().toPath();
        if (!file.toString().toLowerCase(Locale.ROOT).endsWith(".xls")) file = Paths.get(file + ".xls");
        try {
            Files.copy(Paths.get("examples", "医院导入模板.xls"), file);
            app.message("已保存模板到 " + file, false);
        } catch (FileAlreadyExistsException e) {
            app.message("该文件已存在，请使用其他文件名", true);
        } catch (java.io.IOException e) {
            app.message("保存模板失败，请检查 examples 目录或目标路径", true);
        }
    }

    private void choose() {
        JFileChooser picker = new JFileChooser("examples");
        picker.setFileFilter(new FileNameExtensionFilter("Excel 97–2003 (*.xls)", "xls"));
        picker.setAcceptAllFileFilterUsed(false);
        if (picker.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) preview(picker.getSelectedFile().toPath());
    }

    void preview(Path path) {
        file.setText(path.getFileName().toString());
        confirm.setEnabled(false);
        content = null;
        ((DefaultTableModel) table.getModel()).setRowCount(0);
        summary.setText("等待校验结果");
        app.task(() -> {
            if (!path.toString().toLowerCase(Locale.ROOT).endsWith(".xls") || Files.size(path) > 2097152) {
                return Response.error(400, "请选择不超过 2 MiB 的 .xls 文件");
            }
            content = Base64.getEncoder().encodeToString(Files.readAllBytes(path));
            return app.client.request("HOSPITAL_PREVIEW", Collections.singletonMap("content", content));
        }, result -> display(result, true));
    }

    private void submit() {
        confirm.setEnabled(false);
        app.task(() -> app.client.request("HOSPITAL_IMPORT", Collections.singletonMap("content", content)),
                result -> display(result, false));
    }

    private void display(Response result, boolean preview) {
        DefaultTableModel model = (DefaultTableModel) table.getModel();
        model.setRowCount(0);
        model.setColumnIdentifiers(result.isOk()
                ? new String[]{"工作表", "行号", "医生 ID", "姓名", "科室 / 日期", "职称 / 时段", "专长 / 号源"}
                : new String[]{"工作表", "行号", "错误字段及原因"});
        table.getColumnModel().getColumn(1).setPreferredWidth(40);
        table.getColumnModel().getColumn(table.getColumnCount() - 1).setPreferredWidth(result.isOk() ? 180 : 450);
        for (String[] row : result.getRecords()) model.addRow(row);
        summary.setForeground(result.isOk() ? TEAL : new Color(169, 49, 39));
        summary.setText(result.getMessage());
        confirm.setEnabled(result.isOk() && preview);
        if (!confirm.isEnabled()) content = null;
        if (result.isOk() && !preview) app.reload(null);
    }
}
