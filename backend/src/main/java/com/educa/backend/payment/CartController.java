package com.educa.backend.payment;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.payment.dto.CartCheckoutRequest;
import com.educa.backend.payment.dto.CheckoutResponse;
import com.educa.backend.security.CurrentUser;

import jakarta.validation.Valid;

/** Paiement du panier. Le contenu du panier est tenu par le navigateur, pas par le serveur. */
@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private final PaymentService paymentService;

    public CartController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/checkout")
    public CheckoutResponse checkout(@Valid @RequestBody CartCheckoutRequest request) {
        return paymentService.startCartCheckout(CurrentUser.id(), request);
    }
}
