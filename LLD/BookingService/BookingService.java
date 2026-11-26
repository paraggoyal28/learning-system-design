import java.util.List;
import java.util.UUID;

public class BookingService {
    private SeatLockService seatLockService; // Handles Redis Locking
	private PaymentService paymentService; // Handles payment gateway

	public BookingService(SeatLockService seatLockService, PaymentService paymentService) {
		this.seatLockService = seatLockService;
		this.paymentService = paymentService;
	}

	public BookingResponse createBooking(String userId, String showId, List<String> seatIds) {
		boolean locksAcquired = seatLockService.lockSeats(showId, seatIds, userId, 10); // 10 mins TTL

		if (!locksAcquired) {
			throw new RuntimeException("One or more selected seats are already locked or booked.");
		}

		try {
			// Step 2: Calculate total amount based on seat type
			double totalAmount = calculateAmount(showId, seatIds);

			// Step 3: Create booking entity to PENDING state
			Booking booking = new Booking(UUID.randomUUID().toString(),
					userId,
					showId,
					seatIds,
					totalAmount);

			// Step 4: process Payment
			boolean paymentSuccess = paymentService.processPayment(booking.getBookingId(), totalAmount);

			if (paymentSuccess) {
				booking.setStatus(BookingStatus.CONFIRMED);
				seatLockService.confirmSeats(showId, seatIds); // Permanently mark as BOOKED in DB
				return new BookingResponse(booking, "booking confirmed successfully");
			} else {
				booking.setStatus(BookingStatus.CANCELLED);
				seatLockService.releaseSeats(showId, seatIds); // Release locks on failing
				return new BookingResponse(booking, "Payment failed. Booking cancelled");
			}
		} catch (Exception e) {
			// Safely fallback to release locks if an unexpected error occurs
			seatLockService.releaseSeats(showId, seatIds);
			throw new RuntimeException("System error during booking creation: " + e.getMessage());
		}
	}

	private double calculateAmount(String showId, List<String> seatIds) {
		return seatIds.size() * 100.0;
	}

}
