package fh.client.ui.hospital;

import fh.common.entity.Department;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import static fh.client.ui.hospital.HospitalPanel.*;

final class DoctorPanel extends JPanel {
    private final HospitalPanel app;
    private final JComboBox<Department> dept = new JComboBox<>();
    private final JTextField keyword = new JTextField(16);
    private final JTable table = table("医生 ID", "姓名", "科室", "职称", "专长");
    private final JLabel count = new JLabel();
    private final List<String[]> visible = new ArrayList<>();
    private List<String[]> all = Collections.emptyList();

    DoctorPanel(HospitalPanel app) {
        super(new BorderLayout(0, 8));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(15, 12, 12, 12));
        add(bar(new JLabel("科室"), dept, new JLabel("编号、姓名或专长"), keyword,
                button("查询", this::filter), button("重置", () -> {
                    keyword.setText(""); dept.setSelectedIndex(0); filter();
                }), button("刷新", () -> app.reload(null))), BorderLayout.NORTH);
        keyword.addActionListener(e -> filter());
        table.getColumnModel().getColumn(4).setPreferredWidth(260);
        table.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) edit(false); }
        });
        add(HospitalPanel.scroll(table), BorderLayout.CENTER);
        add(bar(button("添加医生", () -> edit(true)), button("修改资料", () -> edit(false)),
                button("删除 / 停用", this::remove), button("查看排班", () -> {
                    String[] row = selected();
                    if (row != null) app.viewSlots(row[0]);
                }), count), BorderLayout.SOUTH);
    }

    void setDepartments() {
        dept.addItem(new Department(0, "全部科室", ""));
        for (Department d : app.departments) dept.addItem(d);
        dept.addActionListener(e -> filter());
    }

    void populate(List<String[]> records) { all = records; filter(); }

    private void filter() {
        Department d = (Department) dept.getSelectedItem();
        String key = keyword.getText().trim();
        DefaultTableModel model = (DefaultTableModel) table.getModel();
        model.setRowCount(0);
        visible.clear();
        for (String[] r : all) {
            if (d.getId() != 0 && !r[4].equals(String.valueOf(d.getId()))) continue;
            if (!r[0].contains(key) && !r[1].contains(key) && !r[3].contains(key)) continue;
            model.addRow(new Object[]{r[0],r[1],r[5],r[2],r[3]});
            visible.add(r);
        }
        count.setText("   共 " + visible.size() + " 位医生");
    }

    private String[] selected() {
        int index = table.getSelectedRow();
        if (index < 0) app.message("请先选择一位医生", true);
        return index < 0 ? null : visible.get(index);
    }

    private void edit(boolean add) {
        String[] r = add ? new String[]{"", "", "", "", ""} : selected();
        if (r == null) return;
        JTextField id = new JTextField(r[0], 18), name = new JTextField(r[1]);
        id.setEditable(add);
        JTextField title = new JTextField(r[2]), specialty = new JTextField(r[3]);
        JPasswordField pwd = new JPasswordField();
        JComboBox<Department> departments = new JComboBox<>();
        for (Department d : app.departments) {
            departments.addItem(d);
            if (r[4].equals(String.valueOf(d.getId()))) departments.setSelectedItem(d);
        }
        if (!form(this, add ? "添加医生" : "修改医生资料", new String[]{"医生 ID（8 位数字）", "姓名", "科室", "职称", "专长",
                add ? "密码（至少 4 位）" : "新密码（留空不修改）"}, id, name, departments, title, specialty, pwd)) return;
        Department d = (Department) departments.getSelectedItem();
        if (d == null) { app.message("暂无科室，请联系数据库负责人", true); return; }
        Map<String,String> fields = new HashMap<>();
        fields.put("id", id.getText().trim()); fields.put("name", name.getText());
        fields.put("deptId", String.valueOf(d.getId())); fields.put("title", title.getText());
        fields.put("specialty", specialty.getText()); fields.put("pwd", new String(pwd.getPassword()));
        app.change(add ? "DOCTOR_ADD" : "DOCTOR_UPDATE", fields, () -> {
            keyword.setText(""); dept.setSelectedIndex(0); app.reload(fields.get("id"));
        });
    }

    private void remove() {
        String[] r = selected();
        if (r != null && JOptionPane.showConfirmDialog(this, "确定删除医生 " + r[1] + "（" + r[0]
                + "）？\n有往日排班或历史预约时将停用并保留记录。", "删除医生", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            app.change("DOCTOR_DELETE", Collections.singletonMap("id", r[0]), () -> app.reload(null));
        }
    }
}
