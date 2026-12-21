export type RoleName = 'ADMIN' | 'MANAGER' | 'TECHNICIAN' | 'CONSUMER';
export type UserStatus = 'ACTIVE' | 'INACTIVE' | 'LOCKED';
export type Availability = 'AVAILABLE' | 'BUSY' | 'UNAVAILABLE';

export interface TechnicianProfile {
  id: number;
  speciality?: string | null;
  serviceZone?: string | null;
  availability: Availability;
  completedInterventions?: number;
  unavailableFrom?: string | null;
  unavailableUntil?: string | null;
}

export interface User {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string | null;
  status: UserStatus;
  failedLoginCount: number;
  createdAt: string;
  role: RoleName;
  technicianProfile?: TechnicianProfile | null;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
}

export interface RegisterUser {
  firstName: string;
  lastName: string;
  email: string;
  phone?: string;
  password: string;
  role: RoleName;
  speciality?: string;
  serviceZone?: string;
}

export interface Workload {
  technicianId: number;
  fullName: string;
  declaredAvailability: Availability;
  activeInterventions: number;
  inProgress: number;
  overdue: number;
  activeByPriority: Record<string, number>;
  workloadScore: number;
  workloadLevel: 'FREE' | 'NORMAL' | 'HIGH' | 'OVERLOADED';
  nextScheduledDate?: string | null;
  completedInterventions: number;
  availabilityConsistent: boolean;
  recommendation: string;
}

export interface PerformanceReport {
  technicianId: number;
  fullName: string;
  speciality?: string | null;
  completedInterventions: number;
  activeInterventions: number;
  averageResolutionHours?: number | null;
  totalLaborCostTnd: number;
  waterSavedM3PerDay: number;
  waterSavedM3PerYear: number;
  criticalLeaksResolved: number;
  buildingsServed: string[];
  badge: string;
  degradedServices: string[];
}

export interface Candidate {
  technicianId: number;
  fullName: string;
  speciality?: string | null;
  serviceZone?: string | null;
  availability: Availability;
  workloadScore: number;
  score: number;
  reasons: string[];
}

export interface Recommendation {
  buildingId: number;
  buildingName: string;
  city: string;
  urgency: string;
  highestLeakRisk: string;
  activeLeaks: number;
  estimatedLossM3Day: number;
  candidates: Candidate[];
  degradedServices: string[];
}

export interface SafeDeactivation {
  user: User;
  interventionsToReassign: number;
  message: string;
}
