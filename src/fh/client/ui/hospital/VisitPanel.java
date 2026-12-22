package fh.client.ui.hospital;

import fh.common.entity.Appointment;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.util.Collections;
import static fh.client.ui.hospital.HospitalPanel.*;

/** 到诊后由医院人员核实预约号，避免把未就诊记录按时间自动计为已完成。 */
final class VisitPanel extends JPanel {
    private final HospitalPanel app;
    private final JTextField day = new JTextField(LocalDate.now().toString(), 11);
    private final JTable table = table("预约号", "时段", "科室", "医生", "患者 ID", "姓名", "状态");
    private final JLabel summary = new JLabel();
    private String loadedDate;

    VisitPanel(HospitalPanel app) {
        super(new BorderLayout(0, 10));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(15, 12, 12, 12));
        table.setAutoCreateRowSorter(true);
        day.addActionListener(e -> load());
        add(bar(new JLabel("就诊日期（yyyy-MM-dd）"), day, button("查询预约", this::load),
                button("今天", () -> { day.setText(LocalDate.now().toString()); load(); }), summary), BorderLayout.NORTH);
        add(HospitalPanel.scroll(table), BorderLayout.CENTER);
        add(bar(button("确认就诊", this::complete), new JLabel("时段开始后，核对预约号与患者信息再确认。已完成的预约不能退号。")),
                BorderLayout.SOUTH);
    }

    private void load() {
        String date = day.getText().trim();
        DefaultTableModel model = (DefaultTableModel) table.getModel();
        model.setRowCount(0);
        summary.setText("");
        app.task(() -> app.client.request("VISIT_LIST", Collections.singletonMap("date", date)), r -> {
            if (!r.isOk()) return;
            loadedDate = date;
            for (String[] a : r.getRecords()) model.addRow(a);
            summary.setText(date + "    共 " + model.getRowCount() + " 条预约");
        });
    }

    private void complete() {
        int row = table.getSelectedRow();
        if (row < 0 || !day.getText().trim().equals(loadedDate)) {
            app.message("请先查询日期并选择预约", true);
            return;
        }
        if (!Appointment.STATUS_BOOKED.equals(table.getValueAt(row, 6))) {
            app.message("仅能确认状态为已预约的记录", true);
            return;
        }
        String number = table.getValueAt(row, 0).toString();
        String message = "确认患者 " + table.getValueAt(row, 5) + " 已就诊？\n" + loadedDate + "    "
                + table.getValueAt(row, 1) + "    " + table.getValueAt(row, 3) + "\n预约号 " + number;
        if (JOptionPane.showConfirmDialog(this, message, "确认就诊", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            app.change("COMPLETE_APPOINTMENT", Collections.singletonMap("appointmentId", number), this::load);
        }
    }
}
