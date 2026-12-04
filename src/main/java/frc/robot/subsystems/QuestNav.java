package frc.robot.subsystems;
import java.util.ArrayList;
import java.util.List;

import edu.wpi.first.apriltag.AprilTagFieldLayout;
import edu.wpi.first.apriltag.AprilTagFields;
import edu.wpi.first.math.Matrix;
import edu.wpi.first.math.VecBuilder;
import edu.wpi.first.math.geometry.Pose2d;
import edu.wpi.first.math.geometry.Pose3d;
import edu.wpi.first.math.geometry.Rotation3d;
import edu.wpi.first.math.geometry.Transform3d;
import edu.wpi.first.math.geometry.Translation3d;
import edu.wpi.first.math.numbers.N1;
import edu.wpi.first.math.numbers.N3;
import edu.wpi.first.networktables.NetworkTableInstance;
import edu.wpi.first.networktables.StructArrayPublisher;
import edu.wpi.first.networktables.StructPublisher;
import edu.wpi.first.wpilibj.DriverStation;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import gg.questnav.questnav.PoseFrame;

public class QuestNav extends SubsystemBase {
    private final gg.questnav.questnav.QuestNav questNav = new gg.questnav.questnav.QuestNav();
    private final CommandSwerveDrivetrain drivetrain;

    private static final double BATTERY_CRITICAL_PERCENT = 10;


    Transform3d ROBOT_TO_QUEST =
    new Transform3d(
          new Translation3d(0.0, 0.0, 0.0),
          new Rotation3d(0.0, 0.0, 0.0));

    private static final Matrix<N3, N1> QUESTNAV_STD_DEVS =
    VecBuilder.fill(
        0.02,       // X position trust (20mm)
        0.02,       // Y position trust (20mm)
        0.0872665); // Rotation trust (5 degrees)

    // private static final AprilTagFieldLayout FIELD_LAYOUT =
    //     AprilTagFieldLayout.loadField(AprilTagFields.kDefaultField);

    // private static final double BATTERY_LOW_PERCENT = 20;
    // private static final double BATTERY_CRITICAL_PERCENT = 10;

    // NT struct publishers for AdvantageScope 3D visualization
    // private final StructArrayPublisher<Pose3d> m_allPosesPub;
    // private final StructArrayPublisher<Pose3d> m_acceptedPosesPub;
    // private final StructArrayPublisher<Pose3d> m_rejectedPosesPub;
    // private final StructPublisher<Pose3d> m_latestPosePub;

    public QuestNav(CommandSwerveDrivetrain drivetrain) {
        this.drivetrain = drivetrain;

        questNav.onLowBattery(20, level ->
        DriverStation.reportWarning("Quest battery low: " + level + "%", false));
    }

    @Override
    public void periodic() {
        // questNav.commandPeriodic();
        SmartDashboard.putBoolean("QuestNav/Connected", questNav.isConnected());
        SmartDashboard.putBoolean("QuestNav/Tracking", questNav.isTracking());
        SmartDashboard.putNumber("QuestNav/Latency", questNav.getLatency());
        questNav.getBatteryPercent().ifPresent(questBattery -> { 
            SmartDashboard.putNumber("QuestNav/Battery%", questBattery);
            if (questBattery < BATTERY_CRITICAL_PERCENT) {
                DriverStation.reportWarning("Quest battery CRITICAL: " + questBattery + "%", false);
            }
        });
        questNav.getTrackingLostCounter().ifPresent(
            c -> SmartDashboard.putNumber("QuestNav/TrackingLostCount", c));

        PoseFrame[] poseFrames = questNav.getAllUnreadPoseFrames();

        for (PoseFrame questFrame : poseFrames) {
            // Make sure the Quest was tracking the pose for this frame
            if (questFrame.isTracking()) {
                // Get the pose of the Quest
                Pose3d questPose = questFrame.questPose3d();
                // Get timestamp for when the data was sent
                double timestamp = questFrame.dataTimestamp();

                // Transform by the mount pose to get your robot pose
                Pose3d robotPose = questPose.transformBy(ROBOT_TO_QUEST.inverse());

                // You can put some sort of filtering here if you would like!

                // Add the measurement to our estimator
                drivetrain.addVisionMeasurement(robotPose.toPose2d(), timestamp, QUESTNAV_STD_DEVS);
            }
        }
    }
    public void resetPose(Pose3d robotPose) {
    Pose3d questPose = robotPose.plus(ROBOT_TO_QUEST);
    questNav.setPose(questPose);
    }

    public void resetPose(Pose2d robotPose) {
        resetPose(new Pose3d(robotPose));
    }
}
