package fh.client.ui;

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
        setLayout(new java.awt.GridBagLayout());
        JPanel card = new JPanel(new BorderLayout(0, 20));
        card.setBackground(java.awt.Color.WHITE);
        card.setBorder(BorderFactory.createEmptyBorder(28, 36, 22, 36));
        JLabel title = new JLabel("个人资料");
        title.setForeground(MainFrame.INK);
        title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD, 18f));
        card.add(title, BorderLayout.NORTH);
        card.add(buildForm(), BorderLayout.CENTER);
        card.add(buildButtons(), BorderLayout.SOUTH);
        add(card);
        loadProfile();
    }

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridLayout(5, 2, 8, 12));
        form.setOpaque(false);
        form.setPreferredSize(new java.awt.Dimension(500, 225));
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
        genderPanel.setOpaque(false);
        maleBtn.setOpaque(false);
        femaleBtn.setOpaque(false);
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
        panel.setOpaque(false);
        JButton saveBtn = new JButton("保存修改");
        saveBtn.addActionListener(e -> saveProfile());
        JButton refreshBtn = new JButton("刷新");
        refreshBtn.addActionListener(e -> loadProfile());
        panel.add(saveBtn);
        panel.add(refreshBtn);
        panel.add(MainFrame.button("注销账户", frame::cancelAccount));
        return panel;
    }

    private void loadProfile() {
        frame.request("PROFILE", java.util.Collections.emptyMap(), resp -> {
            if (!resp.isOk() || resp.getRecords().isEmpty()) return;
            String[] rec = resp.getRecords().get(0);
            idLabel.setText(rec[0]);
            nameField.setText(rec[1]);
            idCardLabel.setText(Validator.maskIdCard(rec[2]));
            phoneField.setText(rec[3]);
            femaleBtn.setSelected("F".equals(rec[4]));
            maleBtn.setSelected("M".equals(rec[4]));
        });
    }

    private void saveProfile() {
        String name = nameField.getText().trim();
        String phone = phoneField.getText().trim();
        String gender = maleBtn.isSelected() ? "M" : "F";
        String reason = Validator.validateName(name);
        if (reason != null) {
            showErr("姓名" + reason);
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
            showErr("密码须为 4 至 128 位，不能包含空白字符");
            return;
        }

        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("name", name);
        params.put("phone", phone);
        params.put("gender", gender);
        params.put("pwd", pwd);
        frame.request("UPDATE_PROFILE", params, resp -> {
            if (resp.isOk()) {
                frame.message("个人信息已更新", false);
                loadProfile();
                JOptionPane.showMessageDialog(this, "修改成功", "提示", JOptionPane.INFORMATION_MESSAGE);
            }
        });
    }

    private void showErr(String msg) {
        JOptionPane.showMessageDialog(this, msg, "提示", JOptionPane.ERROR_MESSAGE);
    }
}