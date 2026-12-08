package fh.client.ui;

import fh.common.Protocol;
import fh.common.Response;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/** 科室浏览 → 医生查询 → 排班查看。 */
public class BrowsePanel extends JPanel {

    private final MainFrame frame;
    private JComboBox<String> deptCombo;
    private JTextField keywordField;
    private DefaultTableModel doctorModel;
    private DefaultTableModel scheduleModel;
    private JLabel doctorCountLabel;

    public BrowsePanel(MainFrame frame) {
        this.frame = frame;
        setLayout(new BorderLayout(6, 6));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(buildTop(), BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                buildDoctorTable(), buildScheduleTable());
        split.setResizeWeight(0.55);
        add(split, BorderLayout.CENTER);

        loadDepartments();
    }

    private JPanel buildTop() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        top.add(new JLabel("科室:"));
        deptCombo = new JComboBox<String>();
        deptCombo.addItem("全部");
        top.add(deptCombo);
        top.add(new JLabel("关键字(姓名/专长):"));
        keywordField = new JTextField(14);
        top.add(keywordField);
        JButton searchBtn = new JButton("查询医生");
        searchBtn.addActionListener(e -> loadDoctors());
        top.add(searchBtn);
        doctorCountLabel = new JLabel("");
        top.add(doctorCountLabel);
        return top;
    }

    private JScrollPane buildDoctorTable() {
        doctorModel = new DefaultTableModel(new Object[]{"医生ID", "姓名", "职称", "科室", "专长"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(doctorModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = table.getSelectedRow();
                if (row >= 0) {
                    String doctorId = (String) doctorModel.getValueAt(row, 0);
                    loadSchedules(doctorId);
                }
            }
        });
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createTitledBorder("医生列表（点击查看排班）"));
        return sp;
    }

    private JScrollPane buildScheduleTable() {
        scheduleModel = new DefaultTableModel(new Object[]{"日期", "时段", "余号", "号源"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(scheduleModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createTitledBorder("排班信息"));
        return sp;
    }

    private void loadDepartments() {
        deptCombo.removeAllItems();
        deptCombo.addItem("全部");
        Response resp = frame.request("DEPT_LIST", new LinkedHashMap<String, String>());
        if (resp != null && resp.isOk()) {
            for (String[] rec : resp.getRecords()) {
                deptCombo.addItem(rec[1]);
            }
        }
        loadDoctors();
    }

    private void loadDoctors() {
        doctorModel.setRowCount(0);
        scheduleModel.setRowCount(0);
        String deptName = (String) deptCombo.getSelectedItem();
        String deptId = "0";
        if (deptName != null && !"全部".equals(deptName)) {
            deptId = resolveDeptId(deptName);
        }
        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("deptId", deptId);
        params.put("keyword", keywordField.getText().trim());
        Response resp = frame.request("DOCTOR_LIST", params);
        if (resp != null && resp.isOk()) {
            for (String[] rec : resp.getRecords()) {
                doctorModel.addRow(new Object[]{rec[0], rec[1], rec[2], rec[5], rec[3]});
            }
            doctorCountLabel.setText("共 " + resp.getRecords().size() + " 位医生");
        }
    }

    private String resolveDeptId(String deptName) {
        Response resp = frame.request("DEPT_LIST", new LinkedHashMap<String, String>());
        if (resp != null && resp.isOk()) {
            for (String[] rec : resp.getRecords()) {
                if (deptName.equals(rec[1])) {
                    return rec[0];
                }
            }
        }
        return "0";
    }

    private void loadSchedules(String doctorId) {
        scheduleModel.setRowCount(0);
        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("doctorId", doctorId);
        Response resp = frame.request("SCHEDULE_LIST", params);
        if (resp != null && resp.isOk()) {
            for (String[] rec : resp.getRecords()) {
                scheduleModel.addRow(new Object[]{rec[3], rec[4], rec[6], rec[5]});
            }
        }
    }
}