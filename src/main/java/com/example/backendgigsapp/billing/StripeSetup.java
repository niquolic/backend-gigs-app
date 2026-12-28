package com.example.backendgigsapp.billing;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Price;
import com.stripe.model.Product;
import com.stripe.model.billingportal.Configuration;
import com.stripe.param.PriceCreateParams;
import com.stripe.param.PriceListParams;
import com.stripe.param.ProductCreateParams;
import com.stripe.param.ProductUpdateParams;
import com.stripe.param.billingportal.ConfigurationCreateParams;
import com.stripe.param.billingportal.ConfigurationListParams;
import com.stripe.param.billingportal.ConfigurationUpdateParams;
import com.stripe.param.billingportal.ConfigurationUpdateParams.Features;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

/**
 * Prepares a Stripe account: the product, its prices in every currency, and the page where customers manage their
 * subscription. It only creates what is missing or different, so it can run again at any time. See docs/stripe.md.
 */
public final class StripeSetup {

    private static final String KEY = "STRIPE_SECRET_KEY";
    /** Kept from the former name of the application: Stripe never changes the ID of a product. */
    private static final String PRODUCT_ID = "gigs_premium";
    /** Shown on the payment page and on the invoices. */
    private static final String PRODUCT_NAME = "Showmory Premium";

    private final StripeClient stripe;

    StripeSetup(StripeClient stripe) {
        this.stripe = stripe;
    }

    public static void main(String[] args) throws IOException, StripeException {
        String key = readKey();
        if (key.isBlank()) {
            stop(KEY + " is empty. Add it to the .env file first: see docs/stripe.md.");
        }
        if (!key.contains("_test_") && !List.of(args).contains("--live")) {
            stop("This key is not a test key. To prepare the real account, add --args=--live.");
        }
        new StripeSetup(StripeGateway.newClient(key, "https://api.stripe.com")).run();
        System.out.println("Stripe is ready.");
    }

    void run() throws StripeException {
        ensureProduct();
        List<String> priceIds = new ArrayList<>();
        for (Plan plan : Plan.values()) {
            priceIds.add(ensurePrice(plan));
        }
        ensurePortal(priceIds);
    }

    private void ensureProduct() throws StripeException {
        try {
            Product product = stripe.v1().products().retrieve(PRODUCT_ID);
            if (PRODUCT_NAME.equals(product.getName())) {
                System.out.println("Product: already there");
                return;
            }
            stripe.v1().products().update(PRODUCT_ID, ProductUpdateParams.builder().setName(PRODUCT_NAME).build());
            System.out.println("Product: renamed");
        } catch (StripeException exception) {
            if (!"resource_missing".equals(exception.getCode())) {
                throw exception;
            }
            stripe.v1().products().create(ProductCreateParams.builder().setId(PRODUCT_ID).setName(PRODUCT_NAME).build());
            System.out.println("Product: created");
        }
    }

    /** An amount cannot change in Stripe: a new price takes the name, and current subscribers keep the former one. */
    private String ensurePrice(Plan plan) throws StripeException {
        Optional<Price> current = stripe.v1().prices().list(PriceListParams.builder()
                .addLookupKey(plan.lookupKey()).setActive(true)
                .addExpand("data.currency_options").build()).getData().stream().findFirst();
        if (current.isPresent() && matches(current.get(), plan)) {
            System.out.println("Price " + plan + ": already there");
            return current.get().getId();
        }
        String mainCurrency = Plan.CURRENCIES.getFirst().toLowerCase();
        PriceCreateParams.Builder params = PriceCreateParams.builder()
                .setProduct(PRODUCT_ID)
                .setLookupKey(plan.lookupKey()).setTransferLookupKey(true)
                .setCurrency(mainCurrency).setUnitAmount(plan.amount())
                .setRecurring(PriceCreateParams.Recurring.builder()
                        .setInterval(plan == Plan.YEARLY ? PriceCreateParams.Recurring.Interval.YEAR
                                : PriceCreateParams.Recurring.Interval.MONTH).build());
        Plan.CURRENCIES.stream().skip(1).forEach(currency -> params.putCurrencyOption(currency.toLowerCase(),
                PriceCreateParams.CurrencyOption.builder().setUnitAmount(plan.amount()).build()));
        String id = stripe.v1().prices().create(params.build()).getId();
        System.out.println("Price " + plan + ": created");
        return id;
    }

    private static boolean matches(Price price, Plan plan) {
        return PRODUCT_ID.equals(price.getProduct())
                && price.getRecurring() != null && plan.interval().equals(price.getRecurring().getInterval())
                && Plan.CURRENCIES.stream().map(String::toLowerCase).allMatch(currency -> {
                    var option = price.getCurrencyOptions() == null ? null : price.getCurrencyOptions().get(currency);
                    return option != null && option.getUnitAmount() != null && option.getUnitAmount() == plan.amount();
                });
    }

    /**
     * The page already there is changed rather than replaced: Stripe refuses to close the default one, which is the
     * first ever created. Any other page of ours is closed, so that the application finds a single one.
     */
    private void ensurePortal(List<String> priceIds) throws StripeException {
        List<Configuration> ours = stripe.v1().billingPortal().configurations()
                .list(ConfigurationListParams.builder().setActive(true).setLimit(100L).build()).getData().stream()
                .filter(StripeGateway::isOurPortal)
                .sorted(Comparator.comparing((Configuration portal) -> Boolean.TRUE.equals(portal.getIsDefault())).reversed())
                .toList();
        String id = ours.isEmpty() ? createPortal() : ours.getFirst().getId();
        stripe.v1().billingPortal().configurations().update(id, portal(priceIds));
        for (Configuration extra : ours.stream().skip(1).toList()) {
            stripe.v1().billingPortal().configurations().update(extra.getId(),
                    ConfigurationUpdateParams.builder().setActive(false).build());
        }
        System.out.println("Customer portal: " + (ours.isEmpty() ? "created" : "updated"));
    }

    /** With the least that Stripe accepts: its real settings are in {@link #portal}. */
    private String createPortal() throws StripeException {
        return stripe.v1().billingPortal().configurations().create(ConfigurationCreateParams.builder()
                .putMetadata(StripeGateway.METADATA_KEY, StripeGateway.PORTAL)
                .setFeatures(ConfigurationCreateParams.Features.builder()
                        .setInvoiceHistory(ConfigurationCreateParams.Features.InvoiceHistory.builder()
                                .setEnabled(true).build()).build())
                .build()).getId();
    }

    private static ConfigurationUpdateParams portal(List<String> priceIds) {
        return ConfigurationUpdateParams.builder()
                .setName(PRODUCT_NAME)
                .setFeatures(Features.builder()
                        // The address of the portal only works in the browser that opened it.
                        .setBrowserBinding(Features.BrowserBinding.builder().setEnabled(true).build())
                        .setInvoiceHistory(Features.InvoiceHistory.builder().setEnabled(true).build())
                        .setPaymentMethodUpdate(Features.PaymentMethodUpdate.builder().setEnabled(true).build())
                        .setCustomerUpdate(Features.CustomerUpdate.builder().setEnabled(true)
                                .addAllowedUpdate(Features.CustomerUpdate.AllowedUpdate.EMAIL)
                                .addAllowedUpdate(Features.CustomerUpdate.AllowedUpdate.ADDRESS).build())
                        // Our own page does it, with the confirmation that the law asks for.
                        .setSubscriptionCancel(Features.SubscriptionCancel.builder().setEnabled(false).build())
                        .setSubscriptionUpdate(Features.SubscriptionUpdate.builder().setEnabled(true)
                                .addDefaultAllowedUpdate(Features.SubscriptionUpdate.DefaultAllowedUpdate.PRICE)
                                .setProrationBehavior(Features.SubscriptionUpdate.ProrationBehavior.ALWAYS_INVOICE)
                                .addProduct(Features.SubscriptionUpdate.Product.builder()
                                        .setProduct(PRODUCT_ID).addAllPrice(priceIds).build()).build())
                        .build())
                .build();
    }

    /** The environment first, then the .env file that the application reads. */
    private static String readKey() throws IOException {
        String value = System.getenv(KEY);
        Path file = Path.of(".env");
        if ((value == null || value.isBlank()) && Files.exists(file)) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(file)) {
                properties.load(reader);
            }
            value = properties.getProperty(KEY);
        }
        return value == null ? "" : value.trim();
    }

    private static void stop(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
