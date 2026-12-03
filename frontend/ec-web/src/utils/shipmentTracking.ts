export interface Shipment {
  id: number
  carrier_name: string
  tracking_no: string
  shipment_no: string
  order_no: string
  status: string
  current_location?: string
  current_node?: string
  estimated_delivery?: string
  address?: string
}

export interface TrackingEvent {
  id: number
  node_time: string
  location?: string
  description?: string
  operator?: string
}

export interface ShipmentTracking {
  shipment: Shipment
  tracking: TrackingEvent[]
}

export function trackingTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}
