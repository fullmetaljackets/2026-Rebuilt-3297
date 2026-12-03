package frc.robot.subsystems;
import gg.questnav.*;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import gg.questnav.questnav.PoseFrame;
import edu.wpi.first.math.geometry.Pose3d;
import edu.wpi.first.math.geometry.Transform3d;
import edu.wpi.first.math.geometry.Translation3d;
import edu.wpi.first.math.geometry.Rotation3d;

public class QuestNav extends SubsystemBase {
    QuestNav questNav = new QuestNav();
    Transform3d ROBOT_TO_QUEST =  
    new Transform3d(
          new Translation3d(0.0, 0.0, 0.0),
          new Rotation3d(0.0, 0.0, 0.0));

    public QuestNav() {
        // Initialize your QuestNav subsystem here
    }

    @Override
    public void periodic() {
        // This method will be called once per scheduler run
        questNav.periodic();
    }
    
}
