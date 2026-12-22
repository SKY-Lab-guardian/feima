package fh.client.ui;

import fh.common.entity.Department;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.List;
import static fh.client.ui.MainFrame.*;

/** 表格选择与排班主键一一对应。丢弃快速切换医生时迟到的旧响应。 */
public final class BrowsePanel extends JPanel {
    private final MainFrame frame;
    private final JComboBox<Department> departments = new JComboBox<>();
    private final JTextField keyword = new JTextField(16);
    private final JTable doctors = table("医生 ID", "姓名", "职称", "科室");
    private final JTable slots = table("日期", "时段", "余号", "总量", "状态");
    private final JTextArea specialty = new JTextArea(3, 20);
    private final JLabel departmentInfo = new JLabel();
    private final JLabel count = new JLabel(), scheduleTitle = new JLabel("出诊排班");
    private final JButton book = button("预约挂号", this::book);
    private final List<String[]> doctorRows = new ArrayList<>(), slotRows = new ArrayList<>();
    private int searchVersion, scheduleVersion;
    private String doctorId;

    public BrowsePanel(MainFrame frame) {
        super(new BorderLayout(12, 12));
        this.frame = frame;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        top.add(new JLabel("科室"));
        top.add(departments);
        top.add(new JLabel("编号、姓名或专长"));
        top.add(keyword);
        top.add(button("查询医生", this::search));
        top.add(count);
        JPanel filter = new JPanel(new BorderLayout());
        filter.add(top, BorderLayout.NORTH);
        departmentInfo.setForeground(INK);
        departmentInfo.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        filter.add(departmentInfo, BorderLayout.SOUTH);
        add(filter, BorderLayout.NORTH);
        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.add(new JLabel("医生列表"), BorderLayout.NORTH);
        left.add(new JScrollPane(doctors), BorderLayout.CENTER);
        specialty.setLineWrap(true);
        specialty.setWrapStyleWord(true);
        specialty.setEditable(false);
        specialty.setForeground(INK);
        specialty.setMargin(new Insets(8, 10, 8, 10));
        left.add(new JScrollPane(specialty), BorderLayout.SOUTH);
        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.add(scheduleTitle, BorderLayout.NORTH);
        slots.getColumnModel().getColumn(0).setPreferredWidth(117);
        slots.getColumnModel().getColumn(1).setPreferredWidth(110);
        right.add(new JScrollPane(slots), BorderLayout.CENTER);
        JPanel options = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        options.add(button("刷新余号", this::refresh));
        options.add(book);
        book.setEnabled(false);
        right.add(options, BorderLayout.SOUTH);
        JPanel body = new JPanel(new GridLayout(1, 2, 18, 0));
        body.add(left);
        body.add(right);
        add(body, BorderLayout.CENTER);
        keyword.addActionListener(e -> search());
        doctors.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) selectDoctor();
        });
        slots.getSelectionModel().addListSelectionListener(e -> {
            int row = slots.getSelectedRow();
            book.setEnabled(row >= 0 && "可预约".equals(slots.getValueAt(row, 4)));
        });
        departments.addItem(new Department(0, "全部科室", ""));
        frame.request("DEPT_LIST", Collections.emptyMap(), r -> {
            if (!r.isOk()) return;
            for (String[] d : r.getRecords()) departments.addItem(new Department(Integer.parseInt(d[0]), d[1], d[2]));
            departments.addActionListener(e -> search());
            search();
        });
    }

    private static DefaultTableModel model(JTable table) { return (DefaultTableModel) table.getModel(); }

    private void search() {
        int version = ++searchVersion;
        String previous = doctorId;
        model(doctors).setRowCount(0);
        doctorRows.clear();
        selectDoctor();
        count.setText("查询中…");
        Department dept = (Department) departments.getSelectedItem();
        Map<String,String> fields = new HashMap<>();
        departmentInfo.setText(dept.getId() == 0 ? "共 " + (departments.getItemCount() - 1)
                + " 个科室，选择科室可查看诊疗范围。" : dept.getName() + "    " + dept.getDescription());
        fields.put("deptId", String.valueOf(dept.getId()));
        fields.put("keyword", keyword.getText().trim());
        frame.request("DOCTOR_LIST", fields, r -> {
            if (version != searchVersion) return;
            count.setText("");
            if (!r.isOk()) return;
            int select = 0;
            for (String[] d : r.getRecords()) {
                if (d[0].equals(previous)) select = doctorRows.size();
                doctorRows.add(d);
                model(doctors).addRow(new Object[]{d[0], d[1], d[2], d[5]});
            }
            count.setText("共 " + doctorRows.size() + " 位医生");
            frame.message(doctorRows.isEmpty() ? "未找到符合条件的医生，请更换关键词" :
                    "选择医生和可预约的时段后点击「预约挂号」。时间均为北京时间。", false);
            if (!doctorRows.isEmpty()) doctors.setRowSelectionInterval(select, select);
        });
    }

    private void selectDoctor() {
        int row = doctors.getSelectedRow();
        doctorId = row < 0 ? null : doctorRows.get(row)[0];
        specialty.setText(row < 0 ? "" : "专长    " + doctorRows.get(row)[3]);
        specialty.setCaretPosition(0);
        refresh();
    }

    void refresh() {
        int version = ++scheduleVersion;
        book.setEnabled(false);
        model(slots).setRowCount(0);
        slotRows.clear();
        scheduleTitle.setText("出诊排班");
        if (doctorId == null) return;
        String name = String.valueOf(doctors.getValueAt(doctors.getSelectedRow(), 1));
        scheduleTitle.setText(name + "    正在查询排班…");
        frame.request("SCHEDULE_LIST", Collections.singletonMap("doctorId", doctorId), r -> {
            if (version != scheduleVersion) return;
            scheduleTitle.setText(name + "    " + (r.isOk() ? "共 " + r.getRecords().size() + " 个时段" : "请重新查询医生"));
            if (!r.isOk()) return;
            LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
            for (String[] s : r.getRecords()) {
                slotRows.add(s);
                boolean started = !now.isBefore(LocalDateTime.parse(s[3] + "T" + s[4].substring(0, 5)));
                String state = started ? "已开始" : "0".equals(s[6]) ? "已满" : "可预约";
                model(slots).addRow(new Object[]{s[3], s[4], s[6], s[5], state});
            }
        });
    }

    private void book() {
        int row = slots.getSelectedRow();
        if (row < 0 || !book.isEnabled()) return;
        String[] s = slotRows.get(row);
        String[] d = doctorRows.get(doctors.getSelectedRow());
        String text = d[5] + "    " + d[1] + "    " + d[2] + "\n" + s[3] + "    " + s[4]
                + "（北京时间）\n就诊时段开始前可取消预约。";
        if (JOptionPane.showConfirmDialog(this, text, "确认预约", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) return;
        Map<String,String> fields = new HashMap<>();
        fields.put("scheduleId", s[0]);
        fields.put("doctorId", s[1]);
        fields.put("schedDate", s[3]);
        fields.put("period", s[4]);
        frame.change("BOOK", fields);
    }
}
