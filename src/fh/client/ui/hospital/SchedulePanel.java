package fh.client.ui.hospital;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.List;
import static fh.client.ui.hospital.HospitalPanel.*;

final class SchedulePanel extends JPanel {
    private final HospitalPanel app;
    private final JComboBox<String> doctor = new JComboBox<>();
    private final JTextField date = new JTextField(10);
    private final JTable table = table("排班号", "日期", "时段", "总号源", "已占用", "剩余");
    private final JLabel total = new JLabel();
    private boolean loading;

    SchedulePanel(HospitalPanel app) {
        super(new BorderLayout(0, 8));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(15, 12, 12, 12));
        doctor.addActionListener(e -> { if (!loading) refresh(); });
        date.addActionListener(e -> refresh());
        add(bar(new JLabel("医生"), doctor, new JLabel("日期（可留空）"), date, button("查询", this::refresh),
                button("全部日期", () -> { date.setText(""); refresh(); })), BorderLayout.NORTH);
        add(HospitalPanel.scroll(table), BorderLayout.CENTER);
        add(bar(button("新增排班", () -> edit(true)), button("修改排班", () -> edit(false)),
                button("删除排班", this::remove), total), BorderLayout.SOUTH);
    }

    private String currentId() {
        return doctor.getSelectedItem() == null ? null : doctor.getSelectedItem().toString().substring(0, 8);
    }

    void populate(List<String[]> doctors, String id) {
        if (id == null) id = currentId();
        loading = true;
        doctor.removeAllItems();
        for (String[] d : doctors) doctor.addItem(d[0] + "   " + d[1] + "   ·   " + d[5]);
        loading = false;
        select(id);
    }

    void select(String id) {
        loading = true;
        for (int i = 0; id != null && i < doctor.getItemCount(); i++) {
            if (doctor.getItemAt(i).startsWith(id)) doctor.setSelectedIndex(i);
        }
        loading = false;
        date.setText("");
        refresh();
    }

    private void refresh() {
        DefaultTableModel model = (DefaultTableModel) table.getModel();
        model.setRowCount(0);
        total.setText("");
        String id = currentId();
        if (id == null) return;
        String day = date.getText().trim();
        if (!day.isEmpty()) {
            try {
                LocalDate.parse(day);
            } catch (DateTimeParseException ex) {
                app.message("日期无效，请按 yyyy-MM-dd 输入真实日期", true);
                return;
            }
        }
        app.task(() -> app.client.request("SCHEDULE_LIST", Collections.singletonMap("doctorId", id)), result -> {
            if (!result.isOk()) return;
            for (String[] r : result.getRecords()) {
                if (day.isEmpty() || day.equals(r[3])) model.addRow(new Object[]{r[0],r[3],r[4],r[5],
                        Integer.parseInt(r[5]) - Integer.parseInt(r[6]),r[6]});
            }
            total.setText("   共 " + model.getRowCount() + " 个时段    ·    仅显示今天及以后的排班");
        });
    }

    private String cell(int column) { return table.getValueAt(table.getSelectedRow(), column).toString(); }

    private boolean selected() {
        if (table.getSelectedRow() >= 0) return true;
        app.message("请先选择一条排班", true);
        return false;
    }

    private void edit(boolean add) {
        if (currentId() == null || (!add && !selected())) return;
        String day = date.getText().trim();
        if (day.isEmpty()) day = LocalDate.now().plusDays(1).toString();
        JTextField when = new JTextField(add ? day : cell(1), 16);
        JComboBox<String> times = new JComboBox<>();
        for (int i = 0; i < 47; i++) {
            LocalTime start = LocalTime.MIDNIGHT.plusMinutes(i * 30);
            times.addItem(start + "-" + start.plusMinutes(30));
        }
        times.setSelectedItem(add ? "08:00-08:30" : cell(2));
        JTextField capacity = new JTextField(add ? "5" : cell(3));
        if (!form(this, add ? "新增排班" : "修改排班", new String[]{"医生", "日期（yyyy-MM-dd）", "时段", "总号源"},
                new JLabel(doctor.getSelectedItem().toString()), when, times, capacity)) return;
        String[] period = times.getSelectedItem().toString().split("-");
        Map<String,String> fields = new HashMap<>();
        if (!add) fields.put("id", cell(0));
        fields.put("doctorId", currentId()); fields.put("schedDate", when.getText().trim());
        fields.put("startTime", period[0]); fields.put("endTime", period[1]);
        fields.put("capacity", capacity.getText().trim());
        app.change(add ? "SCHEDULE_ADD" : "SCHEDULE_UPDATE", fields, () -> {
            date.setText(""); refresh();
        });
    }

    private void remove() {
        if (selected() && JOptionPane.showConfirmDialog(this, "删除 " + cell(1) + " " + cell(2) + " 的排班？",
                "删除排班", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            app.change("SCHEDULE_DELETE", Collections.singletonMap("id", cell(0)), this::refresh);
        }
    }
}
