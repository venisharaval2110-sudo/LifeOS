import java.util.*;
class Employee
{
	int id;
	String name;
	int salary;
	
	void getDetails()
	{
		Scanner sc=new Scanner(System.in);
		System.out.print("Enter id=");
		id=sc.nextInt();
		sc.nextLine();
		System.out.print("Enter name=");
		name=sc.nextLine();
		System.out.print("Enter salary=");
		salary=sc.nextInt();
	}
}
class Male extends Employee
{
	double day,hours,payment;
	void computePay()
	{
		Scanner sc=new Scanner(System.in);
		System.out.print("Enter day for male=");
		day=sc.nextDouble();
		System.out.print("Enter hours for male=");
		hours=sc.nextDouble();
		
		payment=day*hours*salary;
		System.out.print("Weekly payment of Male="+payment);
	}
}
class Female extends Employee
{
	double payment;
	void computePay()
	{
		payment=4*40*salary;
		System.out.print("Weekly payment of Female="+payment);
	}
	public static void main(String args[])
	{
		Employee e=new Female();
		e.getDetails();
		e.computePay();
		Employee e1=new Male();
		e1.getDetails();
		e1.computePay();
	}
}