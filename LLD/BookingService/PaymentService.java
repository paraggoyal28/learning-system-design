public class PaymentService {
	public void pay(double amount) {
		System.out.println("Paying amount: " + amount);
	}

	public boolean processPayment(String bookingId, double totalAmount) {
		System.out.println("Process payment");
		return true;
	}
}
