package fh.server;

import fh.common.BusinessException;
import fh.common.Protocol;
import fh.common.Response;
import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Patient;
import fh.common.entity.Schedule;
import fh.server.hospital.HospitalService;
import fh.server.service.AppointmentService;
import fh.server.service.PatientService;
import fh.server.service.QueryService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.List;

/** 每个客户端连接一个处理器（或由线程池调度）。 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final PatientService patientService;
    private final QueryService queryService;
    private final AppointmentService appointments;
    private final HospitalService hospital;
    private final String adminPassword;
    private final Session session = new Session();

    public ClientHandler(Socket socket, PatientService patientService, QueryService queryService,
                         HospitalService hospital, AppointmentService appointments, String adminPassword) {
        this.appointments = appointments;
        this.hospital = hospital;
        this.adminPassword = adminPassword;
        this.socket = socket;
        this.patientService = patientService;
        this.queryService = queryService;
    }

    @Override
    public void run() {
        try {
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            while (true) {
                byte[] frame = Protocol.readFrame(in);
                if (frame == null) {
                    break; // 对端正常关闭
                }
                Protocol.Request req = Protocol.parseRequest(new String(frame, "UTF-8"));
                Response resp = dispatch(req);
                Protocol.writeFrame(out, Protocol.encodeResponse(resp));
            }
        } catch (IOException e) {
            // 连接异常，直接结束
        } finally {
            session.invalidate();
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private Response dispatch(Protocol.Request req) {
        String cmd = req.command;
        try {
            if ("ADMIN_LOGIN".equals(cmd)) {
                session.invalidate();
                if (adminPassword == null || adminPassword.isEmpty()) return Response.error(403, "请在服务端设置 FEIMA_ADMIN_PASS");
                if (!"admin".equals(req.params.get("id")) || !adminPassword.equals(req.params.get("pwd"))) {
                    return Response.error(401, "管理员账号或密码错误");
                }
                session.loginAdmin();
                return Response.ok("管理员登录成功");
            } else if ("REGISTER".equals(cmd)) {
                return register(req);
            } else if ("LOGIN".equals(cmd)) {
                session.invalidate();
                return login(req);
            } else if ("LOGOUT".equals(cmd)) {
                session.invalidate();
                return Response.ok("已退出登录");
            } else if ("PROFILE".equals(cmd)) {
                return profile();
            } else if ("UPDATE_PROFILE".equals(cmd)) {
                return updateProfile(req);
            } else if ("CANCEL".equals(cmd)) {
                return cancel(req);
            } else if ("DEPT_LIST".equals(cmd)) {
                return deptList();
            } else if ("DOCTOR_LIST".equals(cmd)) {
                return doctorList(req);
            } else if ("SCHEDULE_LIST".equals(cmd)) {
                return scheduleList(req);
            } else if ("BOOK".equals(cmd)) {
                return appointments.book(session, req.params);
            } else if ("CANCEL_APPOINTMENT".equals(cmd)) {
                return appointments.cancel(session, req.params.get("appointmentId"));
            } else if ("COMPLETE_APPOINTMENT".equals(cmd)) {
                return appointments.complete(session, req.params.get("appointmentId"));
            } else if ("MY_APPOINTMENTS".equals(cmd)) {
                return myAppointments();
            } else if ("PING".equals(cmd)) {
                return Response.ok("PONG");
            }
            if (!session.isAdmin()) return Response.error(403, "请使用医院管理员账号登录");
            return hospital.execute(cmd, req.params);
        } catch (BusinessException e) {
            return Response.error(e.getCode(), e.getMessage());
        } catch (Exception e) {
            System.err.println("命令执行失败 " + cmd + " (" + e.getClass().getSimpleName() + ")");
            return Response.error(BusinessException.ERR_SERVER, "服务端处理失败，请稍后重试");
        }
    }

    private Response register(Protocol.Request req) throws Exception {
        Patient p = patientService.register(
                req.params.get("id"), req.params.get("name"), req.params.get("pwd"),
                req.params.get("idCard"), req.params.get("phone"), req.params.get("gender"));
        Response r = Response.ok("注册成功");
        r.addRecord(p.getId(), p.getName(), p.getIdCard(), p.getPhone(), p.getGender());
        return r;
    }

    private Response login(Protocol.Request req) throws Exception {
        Patient p = patientService.login(req.params.get("id"), req.params.get("pwd"));
        session.setPatientId(p.getId());
        Response r = Response.ok("登录成功");
        r.addRecord(p.getId(), p.getName(), p.getIdCard(), p.getPhone(), p.getGender());
        return r;
    }

    private Response profile() throws Exception {
        Patient p = patientService.profile(session);
        Response r = Response.ok("OK");
        r.addRecord(p.getId(), p.getName(), p.getIdCard(), p.getPhone(), p.getGender());
        return r;
    }

    private Response updateProfile(Protocol.Request req) throws Exception {
        if (req.params.containsKey("id") || req.params.containsKey("idCard")) {
            throw new BusinessException(400, "患者ID与身份证号不可修改");
        }
        Patient p = patientService.updateProfile(session, req.params.get("name"),
                req.params.get("pwd"), req.params.get("phone"), req.params.get("gender"));
        Response r = Response.ok("修改成功");
        r.addRecord(p.getId(), p.getName(), p.getIdCard(), p.getPhone(), p.getGender());
        return r;
    }

    private Response cancel(Protocol.Request req) throws Exception {
        patientService.cancel(session, req.params.get("pwd"), req.params.get("force"));
        return Response.ok("注销成功");
    }

    private Response deptList() throws Exception {
        List<Department> list = queryService.deptList();
        Response r = Response.ok("OK");
        for (Department d : list) {
            r.addRecord(String.valueOf(d.getId()), d.getName(),
                    d.getDescription() == null ? "" : d.getDescription());
        }
        return r;
    }

    private Response doctorList(Protocol.Request req) throws Exception {
        List<Doctor> list = queryService.doctorList(req.params.get("deptId"),
                req.params.get("keyword"));
        Response r = Response.ok("OK");
        for (Doctor d : list) {
            r.addRecord(d.getId(), d.getName(), d.getTitle(),
                    d.getSpecialty() == null ? "" : d.getSpecialty(),
                    String.valueOf(d.getDeptId()), d.getDeptName());
        }
        return r;
    }

    private Response scheduleList(Protocol.Request req) throws Exception {
        List<Schedule> list = queryService.scheduleList(req.params.get("doctorId"));
        Response r = Response.ok("OK");
        for (Schedule sc : list) {
            r.addRecord(String.valueOf(sc.getId()), sc.getDoctorId(),
                    String.valueOf(sc.getDeptId()), sc.getSchedDate(), sc.getPeriod(),
                    String.valueOf(sc.getCapacity()), String.valueOf(sc.getRemain()));
        }
        return r;
    }

    private Response myAppointments() throws Exception {
        patientService.profile(session); // 其他连接可能已注销本账号
        List<Appointment> list = queryService.myAppointments(session);
        Response r = Response.ok("OK");
        for (Appointment a : list) {
            r.addRecord(a.getAppointmentNumber(), a.getDoctorId(), a.getDoctorName(),
                    a.getDeptName(), a.getSchedDate(), a.getPeriod(), a.getStatus(),
                    a.getCreateTime() == null ? "" : a.getCreateTime());
        }
        return r;
    }
}