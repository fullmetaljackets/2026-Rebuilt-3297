package frc.robot.subsystems;

import edu.wpi.first.math.geometry.Pose2d;
import edu.wpi.first.math.geometry.Rotation2d;
import edu.wpi.first.wpilibj.DriverStation;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.LimelightHelpers;
import frc.robot.LimelightHelpers.PoseEstimate;
import frc.robot.generated.TunerConstants;

public class Limelight extends SubsystemBase {

  private static final String Intake_LL = "limelight-one";
  private static final String Shooter_LL = "limelight-two";
  private static final double DASHBOARD_UPDATE_PERIOD_SECONDS = 0.1;
  private static final int MIN_TAG_COUNT_FOR_QUEST_RESET = 2;
  private static final double MIN_AVG_TAG_AREA_FOR_QUEST_RESET = 0.8;
  private static final double QUEST_POSE_RESET_REARM_DELAY_SECONDS = 0.5;
  private final CommandSwerveDrivetrain drivetrain;
  private final QuestNavSubsystem questNav;
  private double nextDashboardUpdateTime;
  private double questPoseResetUnqualifiedSince = Double.NaN;
  private boolean questPoseResetArmed = true;
  private String lastQuestPoseResetCamera;

  public Limelight(CommandSwerveDrivetrain drivetrain, QuestNavSubsystem questNav) {
    // Store reference to drivetrain for accessing robot rotation
    this.drivetrain = drivetrain;
    this.questNav = questNav;
    
    // Configure Limelight with your camera mount position
    // Adjust these values to match your camera's physical placement on the robot
    LimelightHelpers.setCameraPose_RobotSpace(Intake_LL, 0.0508, 0.097, 0.7493, 0, 21, 180);
    // LimelightHelpers.setCameraPose_RobotSpace(Intake_LL, 0.0508, 0.0508, 0.7493, 0, 21, 180);
    LimelightHelpers.setCameraPose_RobotSpace(Shooter_LL, 0.31115, 0.231775, 0.206375, 2.6, 35, 0);
    // LimelightHelpers.setCameraPose_RobotSpace(Shooter_LL, 0.31115, 0.225425, 0.206375, 0, 37, 0);
  }

  /**
   * Mirror hub poses between alliances. Field dimensions are taken from
   * `TunerConstants` so they can be tuned centrally.
   */

  /**
   * Get a PoseEstimate for a specific Limelight camera name using MegaTag2
   * This feeds the drivetrain's current rotation to improve pose estimation
   */
  public PoseEstimate getPoseEstimateForName(String limelightName) {
    // Get current robot rotation from drivetrain
    double robotRotationDeg = drivetrain.getState().Pose.getRotation().getDegrees();

    return getPoseEstimateForName(limelightName, robotRotationDeg);
  }

  private PoseEstimate getPoseEstimateForName(String limelightName, double robotRotationDeg) {
    // Tell Limelight the robot's current orientation for better MegaTag2 estimation
    LimelightHelpers.SetRobotOrientation(limelightName, robotRotationDeg, 0, 0, 0, 0, 0);
    
    // Get MegaTag2 pose estimate with robot orientation info
    PoseEstimate estimate = LimelightHelpers.getBotPoseEstimate_wpiBlue_MegaTag2(limelightName);
    
    if (estimate != null && estimate.tagCount > 0) {
      return estimate;
    }
    return null;
  }

  /** Convenience accessors for the two cameras */
  public PoseEstimate getIntakePoseEstimate() {
    return getPoseEstimateForName(Intake_LL);
  }

  public PoseEstimate getShooterPoseEstimate() {
    return getPoseEstimateForName(Shooter_LL);
  }

  private boolean qualifiesForQuestPoseReset(PoseEstimate estimate) {
    return estimate != null
        && estimate.tagCount >= MIN_TAG_COUNT_FOR_QUEST_RESET
        && estimate.avgTagArea > MIN_AVG_TAG_AREA_FOR_QUEST_RESET;
  }

  private String getEstimateStatus(PoseEstimate estimate) {
    if (estimate == null) {
      return "No Target";
    }
    return qualifiesForQuestPoseReset(estimate)
        ? "Meets Quest reset threshold"
        : "Below Quest reset threshold";
  }

  /**
   * Check if we have a valid pose estimate
   * @return true if Limelight has valid AprilTag detections
   */
  public boolean hasValidPoseEstimateForName(String limelightName) {
    PoseEstimate estimate = getPoseEstimateForName(limelightName);
    return estimate != null && LimelightHelpers.getTV(limelightName);
  }

  public boolean hasValidIntakePoseEstimate() {
    return hasValidPoseEstimateForName(Intake_LL);
  }

  public boolean hasValidShooterPoseEstimate() {
    return hasValidPoseEstimateForName(Shooter_LL);
  }

  /**
   * Get the number of AprilTags detected
   * @return Number of AprilTags in view
   */
  public int getTargetCountForName(String limelightName) {
    return (int) LimelightHelpers.getTargetCount(limelightName);
  }
  public int getIntakeTargetCount() {
    return getTargetCountForName(Intake_LL);
  }
  public int getShooterTargetCount() {
    return getTargetCountForName(Shooter_LL);
  }

  

  /**
   * Get the average distance to detected AprilTags
   * @return Distance in meters
   */

  @Override
  public void periodic() {
    double now = Timer.getFPGATimestamp();
    Rotation2d robotRotation = drivetrain.getState().Pose.getRotation();
    double robotRotationDeg = robotRotation.getDegrees();

    PoseEstimate intakeEstimate = getPoseEstimateForName(Intake_LL, robotRotationDeg);
    PoseEstimate shooterEstimate = getPoseEstimateForName(Shooter_LL, robotRotationDeg);

    PoseEstimate resetEstimate = null;
    String resetCamera = null;
    if (qualifiesForQuestPoseReset(intakeEstimate)) {
      resetEstimate = intakeEstimate;
      resetCamera = Intake_LL;
    }
    // if (qualifiesForQuestPoseReset(shooterEstimate)
    //     && (resetEstimate == null
    //         || shooterEstimate.avgTagArea > resetEstimate.avgTagArea)) {
    //   resetEstimate = shooterEstimate;
    //   resetCamera = Shooter_LL;
    // }

    if (resetEstimate == null) {
      if (Double.isNaN(questPoseResetUnqualifiedSince)) {
        questPoseResetUnqualifiedSince = now;
      } else if (now - questPoseResetUnqualifiedSince
          >= QUEST_POSE_RESET_REARM_DELAY_SECONDS) {
        questPoseResetArmed = true;
      }
    } else if (questPoseResetArmed == true) {
      questPoseResetUnqualifiedSince = Double.NaN;
      questNav.resetPose(resetEstimate.pose);
      questPoseResetArmed = false;
      lastQuestPoseResetCamera = resetCamera;
    } else {
      questPoseResetUnqualifiedSince = Double.NaN;
    }

    if (now < nextDashboardUpdateTime) {
      return;
    }
    nextDashboardUpdateTime = now + DASHBOARD_UPDATE_PERIOD_SECONDS;

    //intake limelight debugging values
    SmartDashboard.putBoolean("Intake_LL Has Valid Pose", intakeEstimate == resetEstimate && intakeEstimate != null);
    SmartDashboard.putNumber("Intake_LL Tag Count", intakeEstimate == null ? 0 : intakeEstimate.tagCount);
    SmartDashboard.putNumber("Intake_LL Avg Tag Area (%)", intakeEstimate == null ? 0 : intakeEstimate.avgTagArea);

    //shooter limelight debugging values
    SmartDashboard.putBoolean("Shooter_LL Has Valid Pose", shooterEstimate == resetEstimate && shooterEstimate != null);
    SmartDashboard.putNumber("Shooter_LL Tag Count", shooterEstimate == null ? 0 : shooterEstimate.tagCount);
    SmartDashboard.putNumber("Shooter_LL Avg Tag Area (%)", shooterEstimate == null ? 0 : shooterEstimate.avgTagArea);

    //general debugging values for limelight pose reseting
    SmartDashboard.putString("Vision/Status/Intake", getEstimateStatus(intakeEstimate));
    SmartDashboard.putString("Vision/Status/Shooter", getEstimateStatus(shooterEstimate));
    SmartDashboard.putNumber("Limelight Pose Reset Tag Count", resetEstimate == null ? 0 : resetEstimate.tagCount);
    SmartDashboard.putNumber("Limelight Pose Reset Avg Tag Area", resetEstimate == null ? 0 : resetEstimate.avgTagArea);
    SmartDashboard.putString("Limelight Pose Reset Status", resetEstimate == null ? "Waiting for qualified estimate" : "Reset from " + lastQuestPoseResetCamera);
  }

    /**
   * Return a hub pose that is mirrored for the current alliance. Provide the
   * hub pose defined for the BLUE alliance; this method will return the
   * equivalent pose for the RED alliance by reflecting across the field center.
   *
   * @param hubPoseBlue known Pose2d of the hub for the BLUE alliance coordinate frame
   * @return Pose2d adjusted for the current alliance
   */
  public Pose2d getHubPoseForAlliance() {
  var alliance = DriverStation.getAlliance().orElse(DriverStation.Alliance.Blue);
    if (alliance == DriverStation.Alliance.Red) { 
      return TunerConstants.kHubPoseRed;
    }
    // Blue alliance:
    return TunerConstants.kHubPoseBlue;
  }

  public double getShuttlePoseForAlliance() {
  var alliance = DriverStation.getAlliance().orElse(DriverStation.Alliance.Blue);
    if (alliance == DriverStation.Alliance.Red) { 
      return TunerConstants.kShuttleXRed;
    }
    // Blue alliance:
    return TunerConstants.kShuttleXBlue;
  }



  /**
   * Compute the planar distance between the robot and the hub using field poses.
   * If robotPose is null, this method will attempt to use the Limelight's latest
   * field-relative pose estimate. Returns Double.NaN if no robot pose is available.
   *
   * @param robotPose The robot's field-relative Pose2d (may be null to use Limelight estimate)
   * @param hubPose The hub's known field-relative Pose2d
   * @return distance in meters, or Double.NaN when unavailable
   */
  public double getDistanceToHub(Pose2d robotPose, Pose2d hubPose) {
    Pose2d rp = null;
    if (robotPose != null) {
      rp = robotPose;
    }
    if (rp == null || hubPose == null) {
      return Double.NaN;
    }

    return rp.getTranslation().getDistance(hubPose.getTranslation());
  }

  public double getDistanceToShuttle(Pose2d robotPose, double ShuttleX) {
    Pose2d rp = null;
    if (robotPose != null) {
      rp = robotPose;
    }
    if (rp == null || ShuttleX == Double.NaN) {
      return Double.NaN;
    }

    return Math.abs(robotPose.getX() - ShuttleX);
  }

  public double getRotationToHub(Pose2d robotPose, Pose2d hubPose) {
    Pose2d rp = null;
    if (robotPose != null) {
      rp = robotPose;
    } 
    if (rp == null || hubPose == null) {
      return Double.NaN;
    }

    Rotation2d toHub = new Rotation2d(hubPose.getX() - rp.getX(), hubPose.getY() - rp.getY());
    return toHub.minus(rp.getRotation()).getDegrees();
  }
}
