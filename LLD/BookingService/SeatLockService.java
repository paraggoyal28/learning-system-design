import java.util.List;

public class SeatLockService {

	public boolean lockSeats(String showId, List<String> seatIds, String userId, int ttl) {
		return true;
	}

	public void confirmSeats() {
		System.out.println("Seats confirmed");
	}

	public void confirmSeats(String showId, List<String> seatIds) {
		System.out.println("Seats confirmed");
	}

	public void releaseSeats(String showId, List<String> seatIds) {
		System.out.println("Seats Released");
	}
}
