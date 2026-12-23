package com.example.bankingmanagement.model;

/** Which sign-in page a login came from. Customers and bank staff sign in on separate portals. */
public enum LoginPortal {
    /** Internet banking at /login: customers only. */
    CUSTOMER,
    /** Staff portal at /staff/login: employees and the admin only. */
    STAFF
}
