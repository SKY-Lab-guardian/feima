package fh.client.ui;

import fh.common.Protocol;
import fh.common.Response;
import fh.common.Validator;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;

/** 个人中心：查看并修改本人信息（R13 不允许改 id 与 idCard）。 */
public class ProfilePanel extends JPanel {

    private final MainFrame frame;
    private JTextField nameField;
    private JTextField phoneField;
    private JRadioButton maleBtn;
    private JRadioButton femaleBtn;
    private JLabel idLabel;
    private JLabel idCardLabel;

    public ProfilePanel(MainFrame frame) {
        this.frame = frame;
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        add(buildForm(), BorderLayout.CENTER);
        add(buildButtons(), BorderLayout.SOUTH);
        loadProfile();
    }

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridLayout(5, 2, 8, 12));
        idLabel = new JLabel("-");
        idCardLabel = new JLabel("-");
        nameField = new JTextField();
        phoneField = new JTextField();
        maleBtn = new JRadioButton("男(M)");
        femaleBtn = new JRadioButton("女(F)");
        ButtonGroup group = new ButtonGroup();
        group.add(maleBtn);
        group.add(femaleBtn);
        JPanel genderPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        genderPanel.add(maleBtn);
        genderPanel.add(femaleBtn);

        form.add(new JLabel("患者ID (不可修改):"));
        form.add(idLabel);
        form.add(new JLabel("身份证号 (不可修改):"));
        form.add(idCardLabel);
        form.add(new JLabel("姓名:"));
        form.add(nameField);
        form.add(new JLabel("手机号:"));
        form.add(phoneField);
        form.add(new JLabel("性别:"));
        form.add(genderPanel);
        return form;
    }

    private JPanel buildButtons() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        JButton saveBtn = new JButton("保存修改");
        saveBtn.addActionListener(e -> saveProfile());
        JButton refreshBtn = new JButton("刷新");
        refreshBtn.addActionListener(e -> loadProfile());
        panel.add(saveBtn);
        panel.add(refreshBtn);
        return panel;
    }

    private void loadProfile() {
        Response resp = frame.request("PROFILE", new LinkedHashMap<String, String>());
        if (resp == null || !resp.isOk() || resp.getRecords().isEmpty()) {
            return;
        }
        String[] rec = resp.getRecords().get(0);
        idLabel.setText(rec[0]);
        nameField.setText(rec[1]);
        idCardLabel.setText(rec[2]);
        phoneField.setText(rec[3]);
        if ("F".equals(rec[4])) {
            femaleBtn.setSelected(true);
        } else {
            maleBtn.setSelected(true);
        }
    }

    private void saveProfile() {
        String name = nameField.getText().trim();
        String phone = phoneField.getText().trim();
        String gender = maleBtn.isSelected() ? "M" : "F";
        if (!Validator.checkName(name)) {
            showErr("姓名须为1~20个字符");
            return;
        }
        if (!Validator.checkPhone(phone)) {
            showErr("手机号格式不正确");
            return;
        }
        // 修改密码：弹出对话框
        JPasswordField pwdField = new JPasswordField();
        int r = JOptionPane.showConfirmDialog(this, pwdField,
                "输入新密码（留空则不修改）", JOptionPane.OK_CANCEL_OPTION);
        if (r != JOptionPane.OK_OPTION) {
            return;
        }
        String pwd = new String(pwdField.getPassword());
        if (pwd.length() > 0 && !Validator.checkPassword(pwd)) {
            showErr("密码不少于4位");
            return;
        }

        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("name", name);
        params.put("phone", phone);
        params.put("gender", gender);
        params.put("pwd", pwd);
        Response resp = frame.request("UPDATE_PROFILE", params);
        if (resp != null && resp.isOk()) {
            JOptionPane.showMessageDialog(this, "修改成功", "提示",
                    JOptionPane.INFORMATION_MESSAGE);
            loadProfile();
        }
    }

    private void showErr(String msg) {
        JOptionPane.showMessageDialog(this, msg, "提示", JOptionPane.ERROR_MESSAGE);
    }
}