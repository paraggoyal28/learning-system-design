import java.util.List;

public class Booking {
	String bookingId;
	String userId;
	String showId;
	List<String> seatIds;
	double totalAmount;
	BookingStatus bookingStatus;


	public Booking(String bookingId, String userId, String showId, List<String> seatIds, double totalAmount) {
		this.bookingId = bookingId;
		this.userId = userId;
		this.showId = showId;
		this.seatIds = seatIds;
		this.totalAmount = totalAmount;
	}

	public String getBookingId() {
		return this.bookingId;
	}

	public void setStatus(BookingStatus bookingStatus) {
		this.bookingStatus = bookingStatus;
	}
}
