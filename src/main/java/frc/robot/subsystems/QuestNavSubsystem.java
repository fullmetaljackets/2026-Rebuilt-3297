package frc.robot.subsystems;

import edu.wpi.first.math.Matrix;
import edu.wpi.first.math.VecBuilder;
import edu.wpi.first.math.geometry.Pose2d;
import edu.wpi.first.math.geometry.Pose3d;
import edu.wpi.first.math.geometry.Rotation3d;
import edu.wpi.first.math.geometry.Transform3d;
import edu.wpi.first.math.geometry.Translation3d;
import edu.wpi.first.math.numbers.N1;
import edu.wpi.first.math.numbers.N3;
import edu.wpi.first.math.util.Units;
import edu.wpi.first.wpilibj.DriverStation;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import gg.questnav.questnav.PoseFrame;
import gg.questnav.questnav.QuestNav;

public class QuestNavSubsystem extends SubsystemBase {
    private final QuestNav questNav = new QuestNav();
    private final CommandSwerveDrivetrain drivetrain;

    private static final double BATTERY_LOW_PERCENT = 20;
    private static final double BATTERY_CRITICAL_PERCENT = 10;
    private static final double BATTERY_ALERT_BLINK_PERIOD_SECONDS = 0.5;
    private static final double DASHBOARD_UPDATE_PERIOD_SECONDS = 0.1;
    // private boolean criticalBatteryWarningReported;

    private double nextDashboardUpdateTime;

    private static final Transform3d ROBOT_TO_QUEST =
    new Transform3d(
          new Translation3d(
            Units.inchesToMeters(-8.0), // X: 8.0 inches behind the center of the robot
            Units.inchesToMeters(-11.2), // Y: 11.2 inches to the right of the center of the robot
            Units.inchesToMeters(31.0)), // Z: 31.0 inches above the floor
          new Rotation3d(
              Units.degreesToRadians(0.0),
              Units.degreesToRadians(-7.0),
              Units.degreesToRadians(-90.0)));

    private static final Matrix<N3, N1> QUESTNAV_STD_DEVS =
    VecBuilder.fill(
        0.02,       // X position trust (20mm)
        0.02,       // Y position trust (20mm)
        0.0872665);      // Rotation trust (5 degrees in radians)

    public QuestNavSubsystem(CommandSwerveDrivetrain drivetrain) {
        this.drivetrain = drivetrain;
    }

    @Override
    public void periodic() {
        questNav.commandPeriodic();

        PoseFrame[] poseFrames = questNav.getAllUnreadPoseFrames();
        int appliedFrames = 0;
        Pose2d latestAppliedPose = null;

        for (PoseFrame questFrame : poseFrames) {
            if (questFrame.isTracking() && questNav.isConnected()) {
                // Get the pose of the Quest
                Pose3d questPose = questFrame.questPose3d();
                double timestamp = questFrame.dataTimestamp();

                // Transform by the mount pose to get your robot pose
                Pose3d robotPose = questPose.transformBy(ROBOT_TO_QUEST.inverse());
                Pose2d robotPose2d = robotPose.toPose2d();
                drivetrain.addVisionMeasurement(robotPose2d, timestamp, QUESTNAV_STD_DEVS);
                appliedFrames++;
                latestAppliedPose = robotPose2d;
            }
        }

        double now = Timer.getFPGATimestamp();
        if (now < nextDashboardUpdateTime) {
            return;
        }
        nextDashboardUpdateTime = now + DASHBOARD_UPDATE_PERIOD_SECONDS;

        SmartDashboard.putBoolean("QuestNav/Connected", questNav.isConnected());
        SmartDashboard.putBoolean("QuestNav/Tracking", questNav.isTracking());
        SmartDashboard.putNumber("QuestNav/Latency", questNav.getLatency());
        // questNav.getBatteryPercent().ifPresent(questBattery -> {
        //         SmartDashboard.putNumber("QuestNav/Battery%", questBattery);
        //         if (questBattery < BATTERY_CRITICAL_PERCENT && !criticalBatteryWarningReported) {
        //             DriverStation.reportWarning("Quest battery CRITICAL: " + questBattery + "%", false);
        //             criticalBatteryWarningReported = true;
        //         } else if (questBattery >= BATTERY_CRITICAL_PERCENT) {
        //             criticalBatteryWarningReported = false;
        //         }
        //     });
        var batteryPercent = questNav.getBatteryPercent();
        if (batteryPercent.isPresent()) {
            int percent = batteryPercent.getAsInt();
            boolean lowBattery = percent < BATTERY_LOW_PERCENT;
            boolean criticalBattery = percent < BATTERY_CRITICAL_PERCENT;
            boolean blinkOn = ((long) (now / BATTERY_ALERT_BLINK_PERIOD_SECONDS) % 2) == 0;
            String alertColor = !lowBattery
                ? "#00FF00"
                : blinkOn
                    ? criticalBattery ? "#FF0000" : "#FFFF00"
                    : "#1A1A1A";
            String alertStatus = criticalBattery ? "Critical"
                : lowBattery ? "Low" : "Normal";

            SmartDashboard.putNumber("QuestNav/Battery%", percent);
            SmartDashboard.putString(
                "QuestNav/BatteryAlertText", "Quest battery: " + percent + "%");
            SmartDashboard.putString("QuestNav/BatteryAlertColor", alertColor);
            SmartDashboard.putString("QuestNav/BatteryAlertStatus", alertStatus);
        } else {
            SmartDashboard.putNumber("QuestNav/Battery%", -1);
            SmartDashboard.putString("QuestNav/BatteryAlertText", "Quest battery unavailable");
            SmartDashboard.putString("QuestNav/BatteryAlertColor", "#1A1A1A");
            SmartDashboard.putString("QuestNav/BatteryAlertStatus", "Unavailable");
        }
        questNav.getTrackingLostCounter().ifPresent(
            c -> SmartDashboard.putNumber("QuestNav/TrackingLostCount", c));

        SmartDashboard.putNumber("QuestNav/PoseFramesReceived", poseFrames.length);
        SmartDashboard.putNumber("QuestNav/PoseFramesApplied", appliedFrames);
        if (poseFrames.length > 0) {
            SmartDashboard.putNumber(
                "QuestNav/FrameTimestamp",
                poseFrames[poseFrames.length - 1].dataTimestamp());
        }
        SmartDashboard.putString(
            "QuestNav/Status",
            appliedFrames > 0
                ? "Pose applied"
                : poseFrames.length == 0 ? "Waiting for pose frames" : "No tracked pose applied");
        if (latestAppliedPose != null) {
            SmartDashboard.putNumber("QuestNav/Pose/X", latestAppliedPose.getX());
            SmartDashboard.putNumber("QuestNav/Pose/Y", latestAppliedPose.getY());
            SmartDashboard.putNumber(
                "QuestNav/Pose/HeadingDeg", latestAppliedPose.getRotation().getDegrees());
        }

        Pose2d estimatedPose = drivetrain.getState().Pose;
        SmartDashboard.putNumber("QuestNav/DrivetrainPose/X", estimatedPose.getX());
        SmartDashboard.putNumber("QuestNav/DrivetrainPose/Y", estimatedPose.getY());
        SmartDashboard.putNumber(
            "QuestNav/DrivetrainPose/HeadingDeg", estimatedPose.getRotation().getDegrees());
    }

    public void resetPose(Pose3d robotPose) {
        Pose3d questPose = robotPose.plus(ROBOT_TO_QUEST);
        questNav.setPose(questPose);
    }

    public void resetPose(Pose2d robotPose) {
        resetPose(new Pose3d(robotPose));
    }
}
