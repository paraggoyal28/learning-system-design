public class BookingResponse {
	Booking booking;
	String bookingConfirmedSuccessfully;

	public BookingResponse(Booking booking, String bookingConfirmedSuccessfully) {
		this.booking = booking;
		this.bookingConfirmedSuccessfully = bookingConfirmedSuccessfully;
	}
}
