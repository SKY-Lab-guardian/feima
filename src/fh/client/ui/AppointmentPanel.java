package fh.client.ui;

import fh.common.Response;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.LinkedHashMap;

/** 我的预约：只读列表。 */
public class AppointmentPanel extends JPanel {

    private final MainFrame frame;
    private final DefaultTableModel model;

    public AppointmentPanel(MainFrame frame) {
        this.frame = frame;
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        model = new DefaultTableModel(
                new Object[]{"预约号", "预约日期", "时段", "医生", "科室", "状态"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(120);
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createTitledBorder("我的预约记录"));
        add(sp, BorderLayout.CENTER);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.CENTER));
        JButton refreshBtn = new JButton("刷新");
        refreshBtn.addActionListener(e -> load());
        south.add(refreshBtn);
        add(south, BorderLayout.SOUTH);

        load();
    }

    private void load() {
        model.setRowCount(0);
        Response resp = frame.request("MY_APPOINTMENTS", new LinkedHashMap<String, String>());
        if (resp != null && resp.isOk()) {
            for (String[] rec : resp.getRecords()) {
                // id, doctorId, doctorName, deptName, schedDate, period, status, createTime
                model.addRow(new Object[]{rec[0], rec[4], rec[5], rec[2], rec[3], rec[6]});
            }
        }
    }
}