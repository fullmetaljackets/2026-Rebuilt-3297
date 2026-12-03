package frc.robot.subsystems;

import static edu.wpi.first.units.Units.*;

import com.ctre.phoenix6.SignalLogger;
import com.ctre.phoenix6.StatusCode;
import com.ctre.phoenix6.configs.FeedbackConfigs;
import com.ctre.phoenix6.configs.MotionMagicConfigs;
import com.ctre.phoenix6.configs.MotorOutputConfigs;
import com.ctre.phoenix6.configs.Slot0Configs;
import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.controls.MotionMagicVelocityTorqueCurrentFOC;
import com.ctre.phoenix6.controls.MotionMagicVelocityVoltage;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.InvertedValue;
import com.ctre.phoenix6.signals.NeutralModeValue;

import edu.wpi.first.units.MutableMeasure;
import edu.wpi.first.units.measure.Voltage;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import edu.wpi.first.wpilibj2.command.sysid.SysIdRoutine;


public class FeederMotor extends SubsystemBase{
    
    private TalonFX FeederMotor;
    private TalonFXConfiguration TalonFXConfig;
    private MotorOutputConfigs MotorOutputConfig;
    final MotionMagicVelocityVoltage m_vdReq = new MotionMagicVelocityVoltage(0);
    final MotionMagicVelocityTorqueCurrentFOC m_vdFOCReq = new MotionMagicVelocityTorqueCurrentFOC(0);
    private int m_printCount = 0;

    public FeederMotor() {
        TalonFXConfig = new TalonFXConfiguration();
        MotorOutputConfig = new MotorOutputConfigs();
        MotorOutputConfig.Inverted = InvertedValue.CounterClockwise_Positive;
        MotorOutputConfig.NeutralMode = NeutralModeValue.Coast;
        TalonFXConfig.withMotorOutput(MotorOutputConfig);
        // TalonFXConfig.CurrentLimits.SupplyCurrentLimit = 50;
        // TalonFXConfig.CurrentLimits.SupplyCurrentLimitEnable = true;
        // TalonFXConfig.CurrentLimits.StatorCurrentLimit = 60;
        // TalonFXConfig.CurrentLimits.StatorCurrentLimitEnable = true;
        FeederMotor = new TalonFX(11, "DriveCan");
        FeederMotor.getConfigurator().apply(TalonFXConfig);

        FeedbackConfigs fdc = TalonFXConfig.Feedback;
        fdc.SensorToMechanismRatio = 3.375; // 1 rotation of the sensor results in 1.33 rotations of the mechanism

        Slot0Configs slot0 = TalonFXConfig.Slot0;
        slot0.kS = 0.14496; // Add 0.25 V output to overcome static friction
        slot0.kV = 0.17192; // A velocity target of 1 rps results in 0.12 V output
        slot0.kA = 0.014074; // An acceleration of 1 rps/s requires 0.01 V output
        slot0.kP = 0.3; // A position error of 0.2 rotations results in 12 V output
        slot0.kI = 0; // No output for integrated error
        slot0.kD = 0; // A velocity error of 1 rps results in 0.5 V output

        // Slot0Configs slot0 = TalonFXConfig.Slot0;
        // slot0.kS = 0.2; // Add 0.25 V output to overcome static friction
        // slot0.kV = 0.104; // A velocity target of 1 rps results in 0.12 V output
        // slot0.kA = 0; // An acceleration of 1 rps/s requires 0.01 V output
        // slot0.kP = 0.3; // A position error of 0.2 rotations results in 12 V output
        // slot0.kI = 0; // No output for integrated error
        // slot0.kD = 0; // A velocity error of 1 rps results in 0.5 V output

        // set Motion Magic Velocity settings
        MotionMagicConfigs motionMagicConfigs = TalonFXConfig.MotionMagic;
        motionMagicConfigs.MotionMagicAcceleration = 10;
        motionMagicConfigs.MotionMagicJerk = 0;

        StatusCode status = StatusCode.StatusCodeNotInitialized;
        for (int i = 0; i < 5; ++i) {
            status = FeederMotor.getConfigurator().apply(TalonFXConfig);
            if (status.isOK()) break;
        }
        if (!status.isOK()) {
            System.out.println("Could not configure device. Error: " + status.toString());
        }
    }
 
    public void periodic() {
                if (m_printCount++ > 10) {
            m_printCount = 0;
            SmartDashboard.putNumber("Velocity", FeederMotor.getVelocity().getValueAsDouble());
          }

    }
    public void setFeederSpeed(double velSetpoint, double accSetpoint){
        FeederMotor.setControl(m_vdReq.withVelocity(velSetpoint).withSlot(0).withAcceleration(accSetpoint).withSlot(0));
        // Ryan - give this FOC profile a try
        // FeederMotor.setControl(m_vdFOCReq.withVelocity(velSetpoint).withSlot(0).withAcceleration(accSetpoint).withSlot(0));
        }

    public void FeederMotorRun(double setpoint){
        FeederMotor.set(setpoint);
        // IntakeMotor2.set(setpoint);
    }
    public double getFeederMotorSpeed(){
        return FeederMotor.getVelocity().getValueAsDouble();
    }

    public boolean FeederAtSetPoint(double setpoint, double tolerance){
        return Math.abs(getFeederMotorSpeed() - setpoint) <= tolerance;
    }

    private final SysIdRoutine m_sysIdRoutine = new SysIdRoutine(
        new SysIdRoutine.Config(
            null,        // Use default ramp rate (1 V/s)
            Volts.of(6), // Use dynamic step voltage of 6 V
            null,        // Use default timeout (10 s)
            // Log state with SignalLogger class
            state -> SignalLogger.writeString("SysIdFeeder_State", state.toString())
        ),
        new SysIdRoutine.Mechanism(
            output -> this.setVoltageForSysId(output.in(Volts)),
            log -> {
                log.motor("Feeder")
                    .voltage(Volts.of(FeederMotor.getMotorVoltage().getValueAsDouble()))
                    .angularPosition(Rotations.of(FeederMotor.getPosition().getValueAsDouble()))
                    .angularVelocity(RotationsPerSecond.of(FeederMotor.getVelocity().getValueAsDouble()));
            },
            this
        )
    );

    /**
     * Sets the voltage for SysId testing
     * @param volts The voltage to apply
     */
    public void setVoltageForSysId(double volts) {
        FeederMotor.setVoltage(volts);
    }

    /**
     * Returns a command for the SysId quasistatic test in the forward direction
     */
    public edu.wpi.first.wpilibj2.command.Command sysIdQuasistatic(edu.wpi.first.wpilibj2.command.sysid.SysIdRoutine.Direction direction) {
        return m_sysIdRoutine.quasistatic(direction);
    }

    /**
     * Returns a command for the SysId dynamic test in the forward direction
     */
    public edu.wpi.first.wpilibj2.command.Command sysIdDynamic(edu.wpi.first.wpilibj2.command.sysid.SysIdRoutine.Direction direction) {
        return m_sysIdRoutine.dynamic(direction);
    }


}
