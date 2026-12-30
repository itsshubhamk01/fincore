import { useEffect, useState } from 'react'
import { apiUrl } from '../api/client'
import { Icon } from './Icon'

export function ServiceStatus() {
  const [state, setState] = useState('Checking service')
  useEffect(() => {
    const controller = new AbortController()
    async function check() {
      try {
        const response = await fetch(apiUrl('/actuator/health'), { signal: controller.signal })
        const health = await response.json()
        if (!controller.signal.aborted) setState(health.status === 'UP' ? 'Service online' : 'Service degraded')
      } catch {
        if (!controller.signal.aborted) setState('Service unavailable')
      }
    }
    void check()
    const timer = window.setInterval(check, 30000)
    return () => { controller.abort(); window.clearInterval(timer) }
  }, [])
  return <p className="service-status" role="status"><Icon name="18_dashboard_gauge" />{state}</p>
}
