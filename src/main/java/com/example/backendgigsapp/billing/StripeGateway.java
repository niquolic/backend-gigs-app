package com.example.backendgigsapp.billing;

import com.example.backendgigsapp.config.AccountProperties;
import com.example.backendgigsapp.config.BillingProperties;
import com.example.backendgigsapp.exception.ApiException;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.Invoice;
import com.stripe.model.InvoicePayment;
import com.stripe.model.Price;
import com.stripe.model.Subscription;
import com.stripe.model.billingportal.Configuration;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.CustomerUpdateParams;
import com.stripe.param.InvoiceListParams;
import com.stripe.param.PriceListParams;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.SubscriptionCancelParams;
import com.stripe.param.SubscriptionListParams;
import com.stripe.param.SubscriptionUpdateParams;
import com.stripe.param.billingportal.ConfigurationListParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionListParams;
import com.stripe.param.common.EmptyParam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Every call to Stripe. Its errors become an ApiException, and the card details never come here. */
@Component
public class StripeGateway {

    /** Marks our objects among the other ones of the Stripe account. */
    static final String METADATA_KEY = "gigs";
    static final String PORTAL = "portal";

    private static final Logger logger = LoggerFactory.getLogger(StripeGateway.class);
    private static final Pattern PRIVATE = Pattern.compile("\\S+@\\S+|\\b(?:[srp]k_|whsec_)\\S+");
    private static final String MISSING = "resource_missing";
    /** The second one: the bank of the customer is already taking the money back. */
    private static final Set<String> ALREADY_GIVEN_BACK = Set.of("charge_already_refunded", "charge_disputed");
    private static final String RENEWS_SOON = "invoice.upcoming";
    private static final String PAGE = "/dashboard/subscription";
    private static final String TERMS = "/legal/terms";

    private final BillingProperties properties;
    private final ObjectMapper objectMapper;
    private final String pageUrl;
    private final String termsUrl;
    private final StripeClient client;

    public StripeGateway(BillingProperties properties, AccountProperties accountProperties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.pageUrl = accountProperties.webUrl() + PAGE;
        this.termsUrl = accountProperties.webUrl() + TERMS;
        this.client = properties.isEnabled() ? newClient(properties.secretKey(), properties.apiBase()) : null;
        if (properties.isEnabled() && properties.webhookSecret().isBlank()) {
            logger.warn("STRIPE_WEBHOOK_SECRET is empty: renewals and payment failures will not be followed.");
        }
    }

    static StripeClient newClient(String secretKey, String apiBase) {
        return StripeClient.builder()
                .setApiKey(secretKey)
                .setApiBase(apiBase)
                .setConnectTimeout(5_000)
                .setReadTimeout(10_000)
                .setMaxNetworkRetries(1)
                .build();
    }

    /** The customer does not exist in this Stripe account: deleted there, or created in the other mode. */
    public static class UnknownCustomerException extends RuntimeException {
    }

    public String createCustomer(UUID userId, String login, String email, String language) {
        return call(stripe -> stripe.v1().customers().create(CustomerCreateParams.builder()
                .setName(login)
                .setEmail(email)
                .addPreferredLocale(language)
                .putMetadata("user_id", userId.toString())
                .build())).getId();
    }

    /** Also cancels the subscription at once. The invoices stay in Stripe, as the law requires. */
    public void deleteCustomer(String customerId) {
        try {
            call(stripe -> stripe.v1().customers().delete(customerId));
        } catch (UnknownCustomerException exception) {
            logger.info("The customer was already deleted in Stripe.");
        }
    }

    /** Address given on the payment page, or before. */
    public Optional<String> findEmail(String customerId) {
        return Optional.ofNullable(call(stripe -> stripe.v1().customers().retrieve(customerId)).getEmail());
    }

    /** The open subscription of the customer, or else the latest one. */
    public Optional<Subscription> findSubscription(String customerId) {
        return call(stripe -> stripe.v1().subscriptions().list(SubscriptionListParams.builder()
                .setCustomer(customerId)
                .setStatus(SubscriptionListParams.Status.ALL)
                .setLimit(20L)
                .build())).getData().stream()
                .max(Comparator.comparing((Subscription subscription) -> toState(subscription).isOpen())
                        .thenComparing(Subscription::getCreated));
    }

    /** What is paid stays open until its end. */
    public void cancelAtPeriodEnd(Subscription subscription) {
        update(subscription, SubscriptionUpdateParams.builder().setCancelAtPeriodEnd(true).build());
    }

    /** Takes a cancellation back before the subscription ends. */
    public void resume(Subscription subscription) {
        // An end set from the dashboard of Stripe is a date: it is removed in another way.
        update(subscription, Boolean.TRUE.equals(subscription.getCancelAtPeriodEnd())
                ? SubscriptionUpdateParams.builder().setCancelAtPeriodEnd(false).build()
                : SubscriptionUpdateParams.builder().setCancelAt(EmptyParam.EMPTY).build());
    }

    /**
     * Gives back everything that was paid for this subscription, then ends it. Returns the amount given back.
     * The declaration is written in Stripe first, beside the invoices, as a proof. If a step fails, all of them can
     * run again: a payment is never refunded twice, and the subscription is only closed once the money is on its way.
     */
    public long withdraw(Subscription subscription, String name, Instant declaredAt) {
        update(subscription, SubscriptionUpdateParams.builder()
                .putMetadata("withdrawn_at", declaredAt.toString()).putMetadata("withdrawn_by", name).build());
        long refunded = 0;
        for (Invoice invoice : call(stripe -> stripe.v1().invoices().list(InvoiceListParams.builder()
                .setSubscription(subscription.getId()).setStatus(InvoiceListParams.Status.PAID)
                .setLimit(100L).addExpand("data.payments").build())).getData()) {
            for (InvoicePayment payment : invoice.getPayments().getData()) {
                String paymentIntent = payment.getPayment().getPaymentIntent();
                if ("paid".equals(payment.getStatus()) && paymentIntent != null) {
                    refund(paymentIntent);
                    refunded += payment.getAmountPaid();
                }
            }
        }
        call(stripe -> stripe.v1().subscriptions().cancel(subscription.getId(),
                SubscriptionCancelParams.builder().setInvoiceNow(false).setProrate(false).build()));
        // A change to a cheaper plan leaves a credit: it was given back with the payments.
        call(stripe -> stripe.v1().customers().update(subscription.getCustomer(),
                CustomerUpdateParams.builder().setBalance(0L).build()));
        return refunded;
    }

    private void refund(String paymentIntent) {
        call(stripe -> {
            try {
                return stripe.v1().refunds().create(RefundCreateParams.builder()
                                .setPaymentIntent(paymentIntent)
                                .setReason(RefundCreateParams.Reason.REQUESTED_BY_CUSTOMER).build(),
                        RequestOptions.builder().setIdempotencyKey("withdrawal-" + paymentIntent).build());
            } catch (StripeException exception) {
                if (ALREADY_GIVEN_BACK.contains(Objects.requireNonNullElse(exception.getCode(), ""))) {
                    return null;
                }
                throw exception;
            }
        });
    }

    private void update(Subscription subscription, SubscriptionUpdateParams params) {
        call(stripe -> stripe.v1().subscriptions().update(subscription.getId(), params));
    }

    /** Returns the address of the payment page. The pages opened before stop working, so that nobody pays twice. */
    public String createCheckout(String customerId, UUID userId, Plan plan, String currency, String language) {
        call(stripe -> {
            for (Session open : stripe.v1().checkout().sessions().list(SessionListParams.builder()
                    .setCustomer(customerId).setStatus(SessionListParams.Status.OPEN).build()).getData()) {
                stripe.v1().checkout().sessions().expire(open.getId());
            }
            return null;
        });
        String priceId = findPrice(plan);
        return call(stripe -> stripe.v1().checkout().sessions().create(SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setCustomer(customerId)
                .setClientReferenceId(userId.toString())
                .addLineItem(SessionCreateParams.LineItem.builder().setPrice(priceId).setQuantity(1L).build())
                .setCurrency(currency.toLowerCase())
                // The currency was chosen on our page: Stripe must not offer a converted price.
                .setAdaptivePricing(SessionCreateParams.AdaptivePricing.builder().setEnabled(false).build())
                // We are the seller, with our own terms and refunds. Some Stripe accounts sell in their own name unless
                // told otherwise, and then refuse our texts.
                .setManagedPayments(SessionCreateParams.ManagedPayments.builder().setEnabled(false).build())
                .setLocale("fr".equals(language) ? SessionCreateParams.Locale.FR : SessionCreateParams.Locale.EN)
                .setCustomText(SessionCreateParams.CustomText.builder()
                        .setSubmit(SessionCreateParams.CustomText.Submit.builder()
                                .setMessage(orderNotice(plan, language)).build()).build())
                .setSuccessUrl(pageUrl + "?from=checkout")
                .setCancelUrl(pageUrl)
                .build())).getUrl();
    }

    /** Returns the address of the page where a customer changes their card, their plan, or cancels. */
    public String createPortal(String customerId, String language) {
        String configurationId = findPortal(ConfigurationListParams.builder().setActive(true).setLimit(100L).build());
        return call(stripe -> stripe.v1().billingPortal().sessions().create(
                com.stripe.param.billingportal.SessionCreateParams.builder()
                        .setCustomer(customerId)
                        .setConfiguration(configurationId)
                        .setLocale("fr".equals(language)
                                ? com.stripe.param.billingportal.SessionCreateParams.Locale.FR
                                : com.stripe.param.billingportal.SessionCreateParams.Locale.EN)
                        .setReturnUrl(pageUrl + "?from=portal")
                        .build())).getUrl();
    }

    /** Message of Stripe about a customer: something changed, or their next payment is near. */
    public record Notice(String customerId, boolean renewsSoon) {
    }

    /**
     * Nothing when the message is about something else. The rest of the message is not used: messages can come late,
     * twice or in another order.
     */
    public Optional<Notice> readNotice(String payload, String signature) {
        if (properties.webhookSecret().isBlank()) {
            logger.error("A message of Stripe was refused: STRIPE_WEBHOOK_SECRET is empty.");
            throw unavailable();
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, properties.webhookSecret());
        } catch (SignatureVerificationException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SIGNATURE", "Invalid signature.");
        }
        boolean renewsSoon = RENEWS_SOON.equals(event.getType());
        if (!renewsSoon && !event.getType().startsWith("customer.subscription.")) {
            return Optional.empty();
        }
        JsonNode customer = objectMapper.readTree(event.getDataObjectDeserializer().getRawJson()).path("customer");
        return customer.isString() ? Optional.of(new Notice(customer.stringValue(), renewsSoon)) : Optional.empty();
    }

    /** Beside the button that pays: what the order commits to, as the law asks. */
    private String orderNotice(Plan plan, String language) {
        boolean yearly = plan == Plan.YEARLY;
        return "fr".equals(language)
                ? "Commande avec obligation de paiement. Le montant est prélevé aujourd'hui, puis chaque "
                + (yearly ? "année" : "mois") + " jusqu'à ta résiliation. Tu demandes que l'accès commence tout de "
                + "suite et tu acceptes les [conditions de vente](" + termsUrl + "?lang=fr)."
                : "Order with obligation to pay. The amount is charged today, then every " + (yearly ? "year" : "month")
                + " until you cancel. You ask for your access to start at once and you accept the "
                + "[terms of sale](" + termsUrl + "?lang=en).";
    }

    /** A price that is not ours anymore is not sold: the customer would pay another amount than the one shown. */
    private String findPrice(Plan plan) {
        List<Price> prices = call(stripe -> stripe.v1().prices().list(PriceListParams.builder()
                .addLookupKey(plan.lookupKey()).setActive(true).build())).getData();
        return prices.stream().filter(price -> Objects.equals(price.getUnitAmount(), plan.amount()))
                .findFirst().map(Price::getId).orElseThrow(StripeGateway::notSetUp);
    }

    private String findPortal(ConfigurationListParams params) {
        return call(stripe -> stripe.v1().billingPortal().configurations().list(params)).getData().stream()
                .filter(StripeGateway::isOurPortal).findFirst()
                .map(Configuration::getId).orElseThrow(StripeGateway::notSetUp);
    }

    static boolean isOurPortal(Configuration configuration) {
        return configuration.getMetadata() != null && PORTAL.equals(configuration.getMetadata().get(METADATA_KEY));
    }

    public static SubscriptionState toState(Subscription subscription) {
        // One subscription holds one price: StripeSetup and createCheckout never add another.
        var item = subscription.getItems().getData().getFirst();
        Instant periodEnd = toInstant(item.getCurrentPeriodEnd());
        Instant endsAt = subscription.getCancelAt() != null ? toInstant(subscription.getCancelAt())
                : Boolean.TRUE.equals(subscription.getCancelAtPeriodEnd()) ? periodEnd : null;
        return new SubscriptionState(subscription.getStatus(),
                Plan.ofInterval(item.getPrice().getRecurring().getInterval()).orElse(null),
                // The amount of the main currency: a plan costs the same in each of them.
                item.getPrice().getUnitAmount(), subscription.getCurrency().toUpperCase(),
                toInstant(subscription.getCreated()), periodEnd, endsAt);
    }

    private static Instant toInstant(Long seconds) {
        return seconds == null ? null : Instant.ofEpochSecond(seconds);
    }

    @FunctionalInterface
    private interface StripeCall<T> {
        T run(StripeClient stripe) throws StripeException;
    }

    private <T> T call(StripeCall<T> action) {
        if (client == null) {
            throw unavailable();
        }
        try {
            return action.run(client);
        } catch (StripeException exception) {
            if (MISSING.equals(exception.getCode()) && isAboutCustomer(exception)) {
                throw new UnknownCustomerException();
            }
            logger.error("Stripe refused a request: {} (status {}, code {}, request {})", reasonOf(exception),
                    exception.getStatusCode(), exception.getCode(), exception.getRequestId());
            throw unavailable();
        }
    }

    /** What Stripe answered, without the email addresses that it can repeat, nor any key. */
    static String reasonOf(StripeException exception) {
        String message = exception.getStripeError() == null ? null : exception.getStripeError().getMessage();
        return message == null ? exception.getClass().getSimpleName() : PRIVATE.matcher(message).replaceAll("[hidden]");
    }

    private static boolean isAboutCustomer(StripeException exception) {
        String param = exception.getStripeError() == null ? null : exception.getStripeError().getParam();
        return "customer".equals(param) || "id".equals(param);
    }

    private static ApiException notSetUp() {
        logger.error("The prices or the portal are missing in Stripe, or not up to date: run ./gradlew setupStripe.");
        return unavailable();
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "BILLING_UNAVAILABLE", "Payment is not available.");
    }
}
