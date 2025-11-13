"""시뮬레이션 상태 상수 정의."""

# 시뮬레이션 상태값
class SimulationState:
    """시뮬레이션 상태 상수."""
    INIT = "INIT"
    VERIFY = "VERIFY"
    PRESSURE = "PRESSURE"
    ESCALATE = "ESCALATE"
    EXIT = "EXIT"
    TRAPPED = "TRAPPED"

    @classmethod
    def is_terminal(cls, state: str) -> bool:
        """종료 상태인지 확인 (EXIT, TRAPPED)."""
        return state in (cls.EXIT, cls.TRAPPED)

