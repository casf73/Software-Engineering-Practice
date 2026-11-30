package cn.codelyy.store.commerce;

import cn.codelyy.store.api.CommerceModels.Address;
import cn.codelyy.store.api.CommerceModels.AddressInput;
import cn.codelyy.store.domain.Customer;
import jakarta.persistence.*;

@Entity
@Table(name="shipping_addresses", indexes=@Index(columnList="customer_id"))
class ShippingAddress {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="customer_id") Customer customer;
    @Column(nullable=false, length=80) String recipient;
    @Column(nullable=false, length=30) String phone;
    @Column(nullable=false, length=200) String region;
    @Column(nullable=false, length=200) String detail;
    @Column(nullable=false, name="is_primary") boolean defaultAddress;

    protected ShippingAddress() {}

    void edit(AddressInput input, boolean selected) {
        recipient = input.recipient().strip();
        phone = input.phone().strip();
        region = input.region().strip();
        detail = input.detail().strip();
        defaultAddress = selected;
    }

    Address view() { return new Address(id, recipient, phone, region, detail, defaultAddress); }
}
