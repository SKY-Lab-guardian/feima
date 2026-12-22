package fh.client.ui.hospital;

import fh.client.net.ServerClient;
import fh.common.Response;
import fh.common.entity.Department;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** 管理端工作区。每次只派发一个后台任务，避免同一连接上的响应错配。 */
public final class HospitalPanel extends JPanel {
    static final Color INK = new Color(23, 59, 85), TEAL = new Color(0, 112, 109);
    final ServerClient client;
    final List<Department> departments = new ArrayList<>();
    final JTabbedPane tabs = new JTabbedPane();
    private final JLabel status = new JLabel("正在连接医院服务…");
    private final DoctorPanel doctors;
    private final SchedulePanel schedules;
    private final List<Component> paused = new ArrayList<>();
    private boolean busy;

    public HospitalPanel(ServerClient client, Runnable logout) {
        super(new BorderLayout(0, 12));
        this.client = client;
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(INK);
        header.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 22));
        JLabel title = new JLabel("飞马星球医院    /    医院管理");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
        title.setForeground(Color.WHITE);
        header.add(title, BorderLayout.WEST);
        header.add(button("退出登录", () -> { if (!busy) logout.run(); }), BorderLayout.EAST);
        add(header, BorderLayout.NORTH);
        doctors = new DoctorPanel(this);
        schedules = new SchedulePanel(this);
        tabs.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
        tabs.addTab("  医生管理  ", doctors);
        tabs.addTab("  排班管理  ", schedules);
        tabs.addTab("  批量导入  ", new ImportPanel(this));
        tabs.addTab("  就诊登记  ", new VisitPanel(this));
        tabs.addTab("  统计报表  ", new ReportPanel(this));
        add(tabs, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(0, 24, 14, 24));
        add(status, BorderLayout.SOUTH);
        task(() -> client.request("DEPT_LIST"), result -> {
            if (!result.isOk()) return;
            for (String[] r : result.getRecords()) departments.add(new Department(Integer.parseInt(r[0]), r[1], r[2]));
            doctors.setDepartments();
            reload(null);
        });
    }

    void reload(String select) {
        task(() -> client.request("DOCTOR_LIST"), result -> {
            if (result.isOk()) {
                doctors.populate(result.getRecords());
                schedules.populate(result.getRecords(), select);
            }
        });
    }

    void viewSlots(String id) {
        tabs.setSelectedComponent(schedules);
        schedules.select(id);
    }

    void change(String command, Map<String,String> fields, Runnable refresh) {
        task(() -> client.request(command, fields), response -> {
            if (response.isOk()) {
                refresh.run();
                message(response.getMessage(), false);
            } else {
                JOptionPane.showMessageDialog(this, response.getMessage(), "未保存", JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    void task(Callable<Response> job, Consumer<Response> finish) {
        if (busy) return;
        busy = true;
        pauseControls(tabs);
        tabs.setEnabled(false);
        message("正在处理，请稍候…", false);
        new SwingWorker<Response, Void>() {
            protected Response doInBackground() throws Exception { return job.call(); }
            protected void done() {
                busy = false;
                paused.forEach(item -> item.setEnabled(true));
                paused.clear();
                tabs.setEnabled(true);
                try {
                    Response response = get();
                    message(response.getMessage().equals("OK") ? "已刷新" : response.getMessage(), !response.isOk());
                    finish.accept(response);
                } catch (InterruptedException | ExecutionException e) {
                    message("操作失败，请检查连接或文件后重试。" + (e.getCause() == null ? "" : e.getCause().getMessage()), true);
                }
            }
        }.execute();
    }

    // 只恢复原先可用的控件，预览失败后“确认导入”仍保持禁用。
    private void pauseControls(Container parent) {
        for (Component item : parent.getComponents()) {
            if (item instanceof JButton || item instanceof JComboBox || item instanceof JTextField || item instanceof JTable) {
                if (item.isEnabled()) {
                    item.setEnabled(false);
                    paused.add(item);
                }
            } else if (item instanceof Container) {
                pauseControls((Container) item);
            }
        }
    }

    void message(String text, boolean error) {
        status.setForeground(error ? new Color(169, 49, 39) : TEAL);
        status.setText(text);
    }

    static JButton button(String label, Runnable action) {
        JButton button = new JButton(label);
        button.addActionListener(e -> action.run());
        return button;
    }

    static JScrollPane scroll(JTable table) {
        JScrollPane scroll = new JScrollPane(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.setBorder(BorderFactory.createLineBorder(new Color(202, 216, 222)));
        return scroll;
    }

    static JTable table(String... columns) {
        JTable table = new JTable(new DefaultTableModel(columns, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        });
        table.setRowHeight(33);
        table.setFont(table.getFont().deriveFont(Font.PLAIN, 14f));
        table.setForeground(INK);
        javax.swing.table.DefaultTableCellRenderer header = new javax.swing.table.DefaultTableCellRenderer();
        header.setBackground(new Color(224, 237, 241));
        header.setForeground(INK);
        header.setBorder(BorderFactory.createEmptyBorder(0, 5, 0, 5));
        table.getTableHeader().setDefaultRenderer(header);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(222, 230, 235));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(206, 237, 233));
        table.setSelectionForeground(INK);
        table.getTableHeader().setPreferredSize(new Dimension(0, 32));
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        return table;
    }

    static JPanel bar(Component... items) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 5));
        for (Component item : items) panel.add(item);
        return panel;
    }

    static boolean form(Component owner, String title, String[] labels, JComponent... inputs) {
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 10));
        for (int i = 0; i < labels.length; i++) {
            panel.add(new JLabel(labels[i]));
            panel.add(inputs[i]);
        }
        return JOptionPane.showConfirmDialog(owner, panel, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }
}
