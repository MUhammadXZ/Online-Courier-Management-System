#!/usr/bin/env bash
# End-to-end check against a running stack (app + MySQL).
#   smoke.sh create   registers a customer and a shipment, walks it to DELIVERED, checks errors and payments
#   smoke.sh verify   after an app restart, checks the shipment is still tracked (data lives in MySQL)
set -euo pipefail

BASE="${BASE:-http://localhost:8080}"
STATE="${STATE_FILE:-/tmp/courier-smoke-tracking}"
call() { curl -sf -H 'Content-Type: application/json' "$@"; }
status_of() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
expect() { [ "$1" = "$2" ] || { echo "FAIL: $3 (expected '$2', got '$1')"; exit 1; }; }

case "${1:-create}" in
  create)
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

    track=$(call "$BASE/api/shipments/track/$tracking")
    expect "$(jq -r .status <<<"$track")" DELIVERED "tracked status"
    expect "$(jq '.history | length' <<<"$track")" 4 "history entries"

    payment=$(call -X POST "$BASE/api/payments" -d "{\"shipmentId\":$id,\"amount\":12.50}" | jq -r .id)
    expect "$(call -X PATCH "$BASE/api/payments/$payment/status" -d '{"status":"PAID"}' | jq -r .status)" PAID "payment status"

    expect "$(status_of "$BASE/api/shipments/track/CMS-UNKNOWN")" 404 "unknown tracking number"
    expect "$(status_of -X POST -H 'Content-Type: application/json' "$BASE/api/customers" -d '{"name":"","email":"x"}')" 400 "validation"
    expect "$(status_of -X DELETE "$BASE/api/customers/$customer")" 409 "customer with shipments cannot be deleted"

    echo "$tracking" > "$STATE"
    echo "OK: shipment $tracking created, delivered, paid; error handling behaves"
    ;;
  verify)
    tracking=$(cat "$STATE")
    track=$(call "$BASE/api/shipments/track/$tracking")
    expect "$(jq -r .status <<<"$track")" DELIVERED "status after restart"
    expect "$(jq '.history | length' <<<"$track")" 4 "history after restart"
    echo "OK: $tracking survived an application restart (stored in MySQL)"
    ;;
  *)
    echo "usage: $0 create|verify"; exit 2 ;;
esac
