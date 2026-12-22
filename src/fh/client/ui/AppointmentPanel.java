package fh.client.ui;

import fh.common.entity.Appointment;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Collections;
import static fh.client.ui.MainFrame.*;

/** 已取消记录保留在列表中，排序后仍按当前选中行的 12 位预约号操作。 */
public final class AppointmentPanel extends JPanel {
    private final MainFrame frame;
    private final JTable records = table("预约号", "就诊日期", "时段", "医生", "科室", "状态", "挂号时间");
    private final JLabel count = new JLabel();
    private final JButton cancel = button("取消预约", this::cancel);

    public AppointmentPanel(MainFrame frame) {
        super(new BorderLayout(0, 12));
        this.frame = frame;
        setBorder(BorderFactory.createEmptyBorder(15, 12, 12, 12));
        records.setAutoCreateRowSorter(true);
        records.getColumnModel().getColumn(0).setPreferredWidth(125);
        records.getColumnModel().getColumn(6).setPreferredWidth(180);
        records.getSelectionModel().addListSelectionListener(e -> cancel.setEnabled(
                records.getSelectedRow() >= 0 && Appointment.STATUS_BOOKED.equals(value(5))));
        cancel.setEnabled(false);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        controls.add(count);
        controls.add(button("刷新", this::load));
        controls.add(cancel);
        add(new JLabel("仅可在就诊时段开始前取消预约，取消后号源将退回。时间均为北京时间。"), BorderLayout.NORTH);
        add(new JScrollPane(records), BorderLayout.CENTER);
        add(controls, BorderLayout.SOUTH);
    }

    void load() {
        cancel.setEnabled(false);
        records.clearSelection();
        DefaultTableModel model = (DefaultTableModel) records.getModel();
        model.setRowCount(0);
        count.setText("正在查询…");
        frame.request("MY_APPOINTMENTS", Collections.emptyMap(), r -> {
            model.setRowCount(0);
            count.setText("");
            if (!r.isOk()) return;
            for (String[] a : r.getRecords()) {
                model.addRow(new Object[]{a[0], a[4], a[5], a[2], a[3], a[6], a[7]});
            }
            count.setText(model.getRowCount() == 0 ? "暂无预约" : "共 " + model.getRowCount() + " 条记录");
        });
    }

    private String value(int col) { return String.valueOf(records.getValueAt(records.getSelectedRow(), col)); }

    private void cancel() {
        if (records.getSelectedRow() < 0 || !cancel.isEnabled()) return;
        String number = value(0);
        String message = "确认取消预约 " + number + "？\n" + value(4) + "    " + value(3)
                + "    " + value(1) + "    " + value(2);
        if (JOptionPane.showConfirmDialog(this, message, "取消预约", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION) {
            frame.change("CANCEL_APPOINTMENT", Collections.singletonMap("appointmentId", number));
        }
    }
}
