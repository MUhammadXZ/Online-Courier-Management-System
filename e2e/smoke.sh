#!/usr/bin/env bash
# End-to-end check against a running stack (app + MySQL).
#   smoke.sh create   registers a customer and a shipment, walks it to DELIVERED, checks errors and payments
#   smoke.sh verify   after an app restart, checks the shipment is still tracked (data lives in MySQL)
set -euo pipefail

BASE="${BASE:-http://localhost:8080}"
STATE="${STATE_FILE:-/tmp/courier-smoke-tracking}"
# ADMIN_USERNAME / ADMIN_PASSWORD must match the admin the stack was started with.
login() { # login <username> <password> -> prints a token
  curl -sf -H 'Content-Type: application/json' -X POST "$BASE/api/auth/login" \
    -d "{\"username\":\"$1\",\"password\":\"$2\"}" | jq -r .accessToken
}
TOKEN=""
call() { curl -sf -H 'Content-Type: application/json' -H "Authorization: Bearer $TOKEN" "$@"; }
status_of() { curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TOKEN" "$@"; }
anon_status() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
expect() { [ "$1" = "$2" ] || { echo "FAIL: $3 (expected '$2', got '$1')"; exit 1; }; }

case "${1:-create}" in
  create)
    expect "$(anon_status "$BASE/api/customers")" 401 "API without a token must be rejected"
    expect "$(anon_status -X POST -H 'Content-Type: application/json' "$BASE/api/auth/login" -d '{"username":"admin","password":"wrong"}')" 401 "wrong password"
    TOKEN=$(login "$ADMIN_USERNAME" "$ADMIN_PASSWORD")
    [ -n "$TOKEN" ] && [ "$TOKEN" != null ] || { echo "FAIL: admin login"; exit 1; }
    customer=$(call -X POST "$BASE/api/customers" -d "{\"name\":\"Smoke\",\"email\":\"smoke-$(date +%s%N)@example.com\"}" | jq -r .id)
    office=$(call -X POST "$BASE/api/offices" -d '{"name":"Cairo Hub","location":"Nasr City"}' | jq -r .id)
    shipment=$(call -X POST "$BASE/api/shipments" -d "{\"description\":\"Documents\",\"destination\":\"Berlin\",\"customerId\":$customer,\"originOfficeId\":$office}")
    id=$(jq -r .id <<<"$shipment")
    tracking=$(jq -r .trackingNumber <<<"$shipment")
    expect "$(jq -r .status <<<"$shipment")" CREATED "new shipment status"

    expect "$(status_of -X PATCH -H 'Content-Type: application/json' "$BASE/api/shipments/$id/status" -d '{"status":"DELIVERED"}')" 409 "skipping steps must be rejected"
    for s in IN_TRANSIT OUT_FOR_DELIVERY DELIVERED; do
      call -X PATCH "$BASE/api/shipments/$id/status" -d "{\"status\":\"$s\"}" > /dev/null
    done

    expect "$(anon_status "$BASE/api/shipments/track/$tracking")" 200 "tracking by number is public"
    track=$(call "$BASE/api/shipments/track/$tracking")
    expect "$(jq -r .status <<<"$track")" DELIVERED "tracked status"
    expect "$(jq '.history | length' <<<"$track")" 4 "history entries"

    payment=$(call -X POST "$BASE/api/payments" -d "{\"shipmentId\":$id,\"amount\":12.50}" | jq -r .id)
    expect "$(call -X PATCH "$BASE/api/payments/$payment/status" -d '{"status":"PAID"}' | jq -r .status)" PAID "payment status"

    expect "$(status_of "$BASE/api/shipments/track/CMS-UNKNOWN")" 404 "unknown tracking number"
    expect "$(status_of -X POST -H 'Content-Type: application/json' "$BASE/api/customers" -d '{"name":"","email":"x"}')" 400 "validation"
    expect "$(status_of -X DELETE "$BASE/api/customers/$customer")" 409 "customer with shipments cannot be deleted"

    # roles: a STAFF user can read but not delete
    staff="staff-$(date +%s)"
    call -X POST "$BASE/api/auth/users" -d "{\"username\":\"$staff\",\"password\":\"a-long-staff-password\",\"role\":\"STAFF\"}" > /dev/null
    ADMIN_TOKEN=$TOKEN; TOKEN=$(login "$staff" "a-long-staff-password")
    expect "$(status_of "$BASE/api/customers")" 200 "staff can read"
    expect "$(status_of -X DELETE "$BASE/api/customers/$customer")" 403 "staff cannot delete"
    TOKEN=$ADMIN_TOKEN

    # carrier webhook: signed event applies once, replay is ignored, bad signature is rejected
    if [ -n "${CARRIER_WEBHOOK_SECRET:-}" ]; then
      shipment2=$(call -X POST "$BASE/api/shipments" -d "{\"description\":\"Parcel\",\"destination\":\"Paris\",\"customerId\":$customer}")
      t2=$(jq -r .trackingNumber <<<"$shipment2")
      evt="{\"eventId\":\"smoke-$(date +%s%N)\",\"trackingNumber\":\"$t2\",\"status\":\"IN_TRANSIT\",\"note\":\"scanned\"}"
      sig="sha256=$(printf '%s' "$evt" | openssl dgst -sha256 -hmac "$CARRIER_WEBHOOK_SECRET" | sed 's/^.* //')"
      hook() { curl -s -H 'Content-Type: application/json' -H "X-Signature: $1" -X POST "$BASE/api/webhooks/carrier" -d "$evt"; }
      expect "$(hook "$sig" | jq -r .result)" applied "webhook applies a signed event"
      expect "$(hook "$sig" | jq -r .result)" duplicate "webhook replay is ignored"
      expect "$(curl -s -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -H 'X-Signature: sha256=00' -X POST "$BASE/api/webhooks/carrier" -d "$evt")" 401 "bad webhook signature"
      expect "$(call "$BASE/api/shipments/track/$t2" | jq -r .status)" IN_TRANSIT "status set by webhook"
    fi

    # sessions: changing the password revokes the old token
    pw_user="pw-$(date +%s)"
    call -X POST "$BASE/api/auth/users" -d "{\"username\":\"$pw_user\",\"password\":\"a-long-staff-password\",\"role\":\"STAFF\"}" > /dev/null
    OLD=$(login "$pw_user" "a-long-staff-password")
    expect "$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $OLD" -H 'Content-Type: application/json' "$BASE/api/auth/password" -d '{"currentPassword":"a-long-staff-password","newPassword":"a-different-long-password"}')" 204 "password change"
    expect "$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $OLD" "$BASE/api/customers")" 401 "old token revoked"

    echo "$tracking" > "$STATE"
    echo "OK: shipment $tracking created, delivered, paid; error handling behaves"
    ;;
  verify)
    TOKEN=$(login "$ADMIN_USERNAME" "$ADMIN_PASSWORD")
    tracking=$(cat "$STATE")
    track=$(call "$BASE/api/shipments/track/$tracking")
    expect "$(jq -r .status <<<"$track")" DELIVERED "status after restart"
    expect "$(jq '.history | length' <<<"$track")" 4 "history after restart"
    echo "OK: $tracking survived an application restart (stored in MySQL)"
    ;;
  *)
    echo "usage: $0 create|verify"; exit 2 ;;
esac
